package com.phoneuse.memory

import java.text.Normalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/** Local retrieval only. No prompt interpretation, tool choice, or executable actions. */
internal object MemoryMatch {
    fun normalize(text: String): String {
        // ASCII and precomposed Hangul need no compatibility normalization.
        var uppercase = false
        for (c in text) {
            if (c > '~' && c !in '가'..'힣') return Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
            if (c in 'A'..'Z') uppercase = true
        }
        return if (uppercase) text.lowercase() else text
    }

    // Korean compounds can be written with or without spaces. Never join digits, Latin
    // words, or metadata to the fact itself (e.g. "7 3" must not become "73").
    private fun compact(text: String): String {
        if (' ' !in text || text.none { it in '가'..'힣' }) return text
        return buildString(text.length) {
            text.forEachIndexed { i, c ->
                if (c != ' ' || i == 0 || i == text.lastIndex ||
                    text[i-1] !in '가'..'힣' || text[i+1] !in '가'..'힣') append(c)
            }
        }
    }

    fun key(m: Memory): String = key(m.text, m.date, m.due)

    fun key(text: String, date: String?, due: String?): String {
        val base = compact(normalize(text))
        if (date == null && due == null) return base
        return base +
            (date?.let { "\n" + compact(normalize(it)) } ?: "") +
            (due?.let { "\n" + compact(normalize(it)) } ?: "")
    }

    private fun joins(a: Char, b: Char): Boolean =
        (a.isDigit() && b.isDigit()) || (a in 'a'..'z' && b in 'a'..'z')

    private fun contains(key: String, term: String): Boolean {
        var start = key.indexOf(term)
        while (start >= 0) {
            val end = start + term.length
            if ((start == 0 || !joins(key[start-1], term.first())) &&
                (end == key.length || !joins(term.last(), key[end]))) return true
            start = key.indexOf(term, start + 1)
        }
        return false
    }

    class Query(val terms: List<String>) {
        private val phrase = if (terms.size > 1) compact(terms.joinToString(" ")) else null
        fun matchingTerms(key: String): List<String> = terms.filter { contains(key, it) }

        // Coverage is primary. Only break ties by phrase order, then recency.
        fun score(key: String): Int {
            val hits = terms.count { contains(key, it) }
            return hits * 2 + if (phrase != null && hits == terms.size && contains(key, phrase)) 1 else 0
        }
    }
}

internal fun Memory.safeToRecall() = confidence == Confidence.SURE &&
    MemorySecrets.refusal(listOfNotNull(text, date, due).joinToString("\n")) == null

/** One per chat database. All readers and committed changes share the same generation. */
internal class MemorySnapshots {
    val lock = Mutex()
    val version = MutableStateFlow(0L)
    var index: MemoryIndex? = null
    var confirmedKeys: RecallKeys? = null
}

/** Newest first, guarded by MemorySnapshots.lock. Only changed records need normalization.
 * Buckets avoid sorting thousands of broad matches. No per-query result cache. */
internal class MemoryIndex(initial: List<Memory>) {
    private val rows = ArrayList(initial)
    private val keys = initial.mapTo(ArrayList(initial.size), MemoryMatch::key)
    private val order = compareByDescending<Memory> { it.updatedAt }.thenByDescending { it.id }

    fun snapshot(): List<Memory> = rows.toList()

    fun replace(id: Long, value: Memory?) {
        val previous = rows.indexOfFirst { it.id == id }
        if (previous >= 0) {
            rows.removeAt(previous)
            keys.removeAt(previous)
        }
        if (value != null) {
            require(value.id == id)
            val position = rows.binarySearch(value, order).inv()
            rows.add(position, value)
            keys.add(position, MemoryMatch.key(value))
        }
    }

    fun matches(text: String, limit: Int, confirmedOnly: Boolean, kind: MemoryKind? = null): List<Memory> {
        if (limit <= 0) return emptyList()
        val query = MemoryMatch.Query(MemoryText.terms(text).take(MemoryText.MAX_TERMS))
        if (query.terms.isEmpty()) {
            if (text.isNotBlank()) return emptyList()
            return rows.asSequence().filter { (kind == null || it.kind == kind) && (!confirmedOnly || it.safeToRecall()) }.take(limit).toList()
        }
        val buckets = Array(query.terms.size * 2 + 2) { ArrayList<Memory>() }
        for (i in rows.indices) {
            val m = rows[i]
            if (kind != null && kind != m.kind) continue
            if (confirmedOnly && m.confidence != Confidence.SURE) continue
            val score = query.score(keys[i])
            if (score > 0) buckets[score].add(m)
        }
        return buckets.reversedArray().asSequence().flatMap { it.asSequence() }
            .filter { !confirmedOnly || it.safeToRecall() }.take(limit).toList()
    }
}

// A hash collision can only add work. Every surviving row still gets exact matching.
private fun pairHash(text: String, i: Int) = (text[i].code * 131 + text[i + 1].code) and 65535

private fun mask(text: String): Long {
    var bits = 0L
    for (i in 0 until text.lastIndex) bits = bits or (1L shl pairHash(text, i))
    return bits
}

/** Ranked IDs for the prompt path. Load full rows in small batches, continuing past unsafe rows. */
internal class RecallKeys(private val rows: ArrayList<Entry>) {
    data class Entry(val id: Long, val updated: Long, val key: String) {
        val mask = mask(key)
    }

    // Count pairs in the current snapshot. Edits and deletes also remove their contribution.
    private val pairs = IntArray(65536)
    init { for (row in rows) count(row.key, 1) }

    private fun count(key: String, delta: Int) {
        for (i in 0 until key.lastIndex) pairs[pairHash(key, i)] += delta
    }

    fun possible(term: String): Boolean {
        for (i in 0 until term.lastIndex) if (pairs[pairHash(term, i)] == 0) return false
        return true
    }

    private val order = compareByDescending<Entry> { it.updated }.thenByDescending { it.id }

    fun replace(id: Long, value: Memory?) {
        val previous = rows.indexOfFirst { it.id == id }
        if (previous >= 0) count(rows.removeAt(previous).key, -1)
        if (value != null && value.confidence == Confidence.SURE) {
            val entry = Entry(id, value.updatedAt, MemoryMatch.key(value))
            count(entry.key, 1)
            rows.add(rows.binarySearch(entry, order).inv(), entry)
        }
    }

    fun matches(text: String, limit: Int, load: (List<Long>) -> List<Memory>): List<Memory> {
        if (limit <= 0) return emptyList()
        val query = MemoryMatch.Query(MemoryText.terms(text).take(MemoryText.MAX_TERMS))
        if (query.terms.isEmpty() && text.isNotBlank()) return emptyList()
        val buckets = Array(query.terms.size * 2 + 2) { ArrayList<Entry>() }
        val needed = query.terms.filter(::possible)
        if (needed.isEmpty() && query.terms.isNotEmpty()) return emptyList()
        val filter = needed.isNotEmpty() && needed.all { it.length > 1 }
        val bits = if (!filter) 0L else needed.fold(0L) { bits, term -> bits or (1L shl pairHash(term, 0)) } // first pair suffices
        for (row in rows) {
            if (filter && row.mask and bits == 0L) continue
            val score = if (query.terms.isEmpty()) 1 else query.score(row.key)
            if (score > 0) buckets[score].add(row)
        }
        return buckets.reversedArray().asSequence().flatMap { it.asSequence() }
            .map { it.id }.chunked(limit.coerceAtMost(64)).flatMap { ids ->
                val records = load(ids).associateBy { it.id }
                ids.mapNotNull(records::get)
            }.filter { it.safeToRecall() }.take(limit).toList()
    }
}
