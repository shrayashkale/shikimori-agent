package com.phoneuse.ui.chat

import com.phoneuse.i18n.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutineRunLineTest {
    @Test fun aRoutinePromptShowsItsTitle() {
        assertEquals("아침 날씨", RoutineRunLine.title("[루틴 '아침 날씨' · 8:00 · 매일]\n날씨 알려줘\n\n자동으로 실행된 루틴이에요."))
        assertEquals("Mom's commute", RoutineRunLine.title("[Routine 'Mom's commute' · When I leave Home]\nCheck traffic"))
        assertEquals("뉴스", RoutineRunLine.title("[루틴 '뉴스' · 카톡 알림 · '속보']\n요약해줘"))
    }

    @Test fun ordinaryMessagesAreNotRoutineRuns() {
        assertNull(RoutineRunLine.title("루틴 만들어줘: 매일 8시에 날씨"))
        assertNull(RoutineRunLine.title("[루틴 '반쯤"))
        assertNull(RoutineRunLine.title("[Routine 'x' no separator]"))
    }

    @Test fun theLineSaysTheRoutineRan() {
        val before = Lang.korean
        try {
            Lang.korean = true
            assertEquals("루틴 '아침 날씨' 실행", RoutineRunLine.text("아침 날씨"))
            Lang.korean = false
            assertEquals("Ran routine 'Commute'", RoutineRunLine.text("Commute"))
        } finally {
            Lang.korean = before
        }
    }
}
