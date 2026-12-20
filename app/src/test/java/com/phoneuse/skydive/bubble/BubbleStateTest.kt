package com.phoneuse.skydive.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleStateTest {
    @Test
    fun `a reply written word by word stays one line`() {
        val s = BubbleState().said("열어 줘").replied("설정을").replied("설정을 열게요", update = true)
        assertEquals(listOf("열어 줘", "설정을 열게요"), s.talk.map { it.text })
        assertEquals("설정을 열게요", s.peeked?.text)
    }

    @Test
    fun `an update after the user spoke starts a new line`() {
        val s = BubbleState().replied("하나").said("둘").replied("셋", update = true)
        assertEquals(listOf("하나", "둘", "셋"), s.talk.map { it.text })
    }

    @Test
    fun `nothing peeks over the open panel, and opening it ends the peek`() {
        assertNull(BubbleState().opened().replied("답").peek)
        assertNull(BubbleState().replied("답").opened().peek)
        assertNull(BubbleState().replied("답").said("다음").peek)
    }

    @Test
    fun `an old timer does not hide a newer line`() {
        val first = BubbleState().replied("하나")
        val second = first.noticed("둘")
        assertEquals("둘", second.peekOver(first.peek!!).peeked?.text)
        assertNull(second.peekOver(second.peek!!).peek)
    }

    @Test
    fun `blank text is ignored and only recent lines are kept`() {
        assertTrue(BubbleState().said("  ").talk.isEmpty())
        val s = (1..100).fold(BubbleState()) { state, i -> state.replied("$i") }
        assertEquals(BubbleState.KEPT, s.talk.size)
        assertEquals("100", s.talk.last().text)
    }
}
