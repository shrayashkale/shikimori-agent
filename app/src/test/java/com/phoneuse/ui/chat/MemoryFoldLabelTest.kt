package com.phoneuse.ui.chat

import com.phoneuse.i18n.Lang
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MemoryFoldLabelTest {
    private var before = false

    @Before fun korean() {
        before = Lang.korean
        Lang.korean = true
    }

    @After fun restore() {
        Lang.korean = before
    }

    @Test fun oneSavedMemory() = assertEquals("기억 저장됨", MemoryFoldLabel.of(1, 1, 0, 0))

    @Test fun severalSavedCountTheOnesStillThere() {
        assertEquals("기억 3개 저장됨", MemoryFoldLabel.of(3, 3, 0, 0))
        assertEquals("기억 2개 저장됨", MemoryFoldLabel.of(3, 2, 0, 0))
        assertEquals("기억 저장됨", MemoryFoldLabel.of(3, 1, 0, 0))
    }

    @Test fun undoneOnceNoneIsLeft() {
        assertEquals("기억 취소됨", MemoryFoldLabel.of(1, 0, 0, 0))
        assertEquals("기억 2개 취소됨", MemoryFoldLabel.of(2, 0, 0, 0))
    }

    @Test fun forgettingAndRestoring() {
        assertEquals("기억 잊음", MemoryFoldLabel.of(0, 0, 1, 0))
        assertEquals("기억 2개 잊음", MemoryFoldLabel.of(0, 0, 3, 1))
        assertEquals("기억 되돌림", MemoryFoldLabel.of(0, 0, 1, 1))
    }

    @Test fun bothInOneReply() = assertEquals("기억 저장됨 · 기억 잊음", MemoryFoldLabel.of(1, 1, 1, 0))

    @Test fun english() {
        Lang.korean = false
        assertEquals("Memory saved", MemoryFoldLabel.of(1, 1, 0, 0))
        assertEquals("2 memories saved", MemoryFoldLabel.of(2, 2, 0, 0))
    }
}
