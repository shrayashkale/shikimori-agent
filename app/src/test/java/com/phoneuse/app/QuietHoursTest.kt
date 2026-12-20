package com.phoneuse.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {
    @Test fun quietHoursCrossMidnight() {
        val q = QuietHours(on = true, startMin = 23 * 60, endMin = 7 * 60)
        assertTrue(q.contains(23 * 60))
        assertTrue(q.contains(3 * 60))
        assertFalse(q.contains(7 * 60))
        assertFalse(q.contains(12 * 60))
        assertFalse(q.copy(on = false).contains(3 * 60))
        val day = QuietHours(on = true, startMin = 13 * 60, endMin = 14 * 60)
        assertTrue(day.contains(13 * 60 + 30))
        assertFalse(day.contains(14 * 60))
    }
}
