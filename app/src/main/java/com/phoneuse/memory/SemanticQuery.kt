package com.phoneuse.memory

import android.content.res.AssetManager
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

internal data class Related(val word: String, val similarity: Int)

/** Immutable, memory-mapped Numberbatch neighbours. Only the requested records are decoded.
 * See tools/build_memory_graph.py for the data format and assets/related-NOTICE.txt for attribution. */
internal class RelatedGraph(private val data: ByteBuffer) {
    private val count = data.getInt(4)
    init {
        require(data.getInt(0) == 0x4d524731 && count in 1..65535)
    }

    private fun offset(i: Int) = data.getInt(8 + 4*i)
    private fun byte(at: Int) = data.get(at).toInt() and 255
    private fun word(at: Int): String {
        val bytes = ByteArray(byte(at))
        data.duplicate().apply { position(at + 1) }.get(bytes)
        return bytes.decodeToString()
    }

    fun neighbors(term: String): List<Related> {
        var lo = 0
        var hi = count - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val pos = offset(mid)
            val order = term.compareTo(word(pos))
            if (order < 0) hi = mid - 1
            else if (order > 0) lo = mid + 1
            else {
                val start = pos + 1 + byte(pos)
                return List(byte(start)) { n ->
                    val at = start + 1 + 3*n
                    Related(word(offset(data.getShort(at).toInt() and 65535)), byte(at + 2))
                }
            }
        }
        return emptyList()
    }

    companion object {
        fun open(assets: AssetManager): RelatedGraph? = try {
            assets.openFd("related.bin").use { fd ->
                fd.createInputStream().use { input ->
                    RelatedGraph(input.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length))
                }
            }
        } catch (_: java.io.IOException) {
            null // Missing or compressed asset. Ordinary lexical recall is still available.
        }
    }
}

/** Pure query expansion. A word contributes at most once on each side. No generated words
 * become facts, and an ambiguous single association cannot displace a literal match. */
internal class SemanticQuery(
    terms: List<String>,
    possible: (String) -> Boolean = { true },
    neighbors: (String) -> List<Related>,
) {
    private val literal = MemoryMatch.Query(terms)
    private data class Link(val source: String, val target: String, val weight: Int)

    private val links = terms.flatMap { source ->
        var sameLanguageRank = 0
        var translationRank = 0
        neighbors(source).mapNotNull { edge ->
            val sameLanguage = (source.first() in '가'..'힣') == (edge.word.first() in '가'..'힣')
            if (sameLanguage) sameLanguageRank++ else translationRank++
            // Prefer a close same-language paraphrase when translations compete with it.
            val penalty = when {
                // A translated modifier alone is weak evidence about the subject.
                // It can still support another independent match.
                !sameLanguage && terms.size > 1 && (source != terms.first() || translationRank > 2) -> 55
                !sameLanguage -> 20
                sameLanguageRank > 2 -> 25
                else -> 0
            }
            if (edge.word in terms || edge.similarity < MIN_PAIR) null
            else Link(source, edge.word, edge.similarity - penalty)
        }
    }.sortedByDescending { it.weight }.take(64).filter { possible(it.target) }

    // The build script admits only lower-case Latin and Hangul words. Korean particles
    // attach to nouns, whereas English must match the full token.
    val fts = links.map { it.target }.distinct().joinToString(" OR ") {
        if (it.first() in '가'..'힣') "$it*" else it
    }

    fun best(candidates: List<Memory>, literalHits: Int): Memory? {
        var winner: Memory? = null
        var best = literalHits * 255
        var runnerUp = 0
        for (m in candidates) {
            val key = MemoryMatch.key(m)
            val matched = literal.matchingTerms(key)
            val extra = alignment(m.text, matched)
            val score = matched.size * 255 + extra
            if (extra == 0 || score < MIN_SINGLE || !m.safeToRecall()) continue
            if (score > best) {
                runnerUp = best
                best = score
                winner = m
            } else runnerUp = maxOf(runnerUp, score)
        }
        return winner?.takeIf { best - runnerUp >= MARGIN }
    }

    // Exact maximum-weight alignment over the small set of matched query words (at most
    // MAX_TERMS). A greedy choice could consume the only translation of another word.
    private fun alignment(text: String, matched: List<String>): Int {
        val options = mutableMapOf<String, MutableList<Link>>()
        for (word in MemoryText.words(text).distinct()) {
            if (matched.any { word.startsWith(it) }) continue
            for (link in links) {
                if (link.source in matched) continue
                if (word == link.target || word.first() in '가'..'힣' && word.startsWith(link.target)) {
                    options.getOrPut(word) { mutableListOf() }.add(link)
                }
            }
        }
        if (options.isEmpty()) return 0
        if (options.size == 1) return options.values.first().first().weight
        val sources = options.values.flatten().map { it.source }.distinct()
        val scores = IntArray(1 shl sources.size)
        for (edges in options.values) {
            for (mask in scores.lastIndex downTo 0) {
                for (edge in edges) {
                    val bit = 1 shl sources.indexOf(edge.source)
                    if (mask and bit == 0) {
                        scores[mask or bit] = maxOf(scores[mask or bit], scores[mask] + edge.weight)
                    }
                }
            }
        }
        return scores.max()
    }

    private companion object {
        const val MIN_PAIR = 145 // minimum raw similarity for each link
        const val MIN_SINGLE = 204 // .80 after language and rank penalties
        const val MARGIN = 10
    }
}
