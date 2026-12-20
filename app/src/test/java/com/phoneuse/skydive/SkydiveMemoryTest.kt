package com.phoneuse.skydive

import com.phoneuse.memory.Confidence
import com.phoneuse.memory.Memory
import com.phoneuse.memory.MemoryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkydiveMemoryTest {
    private fun m(id: Long, text: String, kind: MemoryKind = MemoryKind.ME) = Memory(id, text, kind, Confidence.SURE, 1, 1)

    @Test fun nothingRememberedAddsNoSection() = assertEquals("", SkydiveMemory.lines(emptyList()))

    @Test fun matchedComeFirstWithoutRepeats() {
        val text = SkydiveMemory.lines(listOf(m(2, "회사는 판교"), m(1, "집은 성수동", MemoryKind.PLACE), m(2, "회사는 판교")))
        val body = text.lines().drop(1)
        assertEquals(listOf("- (me) 회사는 판교", "- (place) 집은 성수동"), body)
    }

    @Test fun staysWithinTwelveLines() {
        val text = SkydiveMemory.lines((1L..30L).map { m(it, "기억 $it") })
        assertEquals(12, text.lines().size - 1)
    }

    @Test fun theSessionContextCarriesIt() {
        val ctx = SkydivePrompts.context(SkydiveDisplay(1080, 2400, 1080, 2400), SkydiveSignaling.Replies.OVERLAY, false, memory = SkydiveMemory.lines(listOf(m(1, "집은 성수동"))))
        assertTrue(ctx.endsWith("- (me) 집은 성수동"))
        assertTrue(ctx.contains(SkydiveMemory.HEADER))
    }
}
