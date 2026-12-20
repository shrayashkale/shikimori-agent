package com.phoneuse.usage

import com.phoneuse.i18n.Lang
import okhttp3.Headers.Companion.headersOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlanLimitsTest {
    private val saved = Lang.korean
    private val now = 1_800_000_000_000L

    @After
    fun restore() {
        Lang.korean = saved
        PlanLimitsFeed.clear()
    }

    private fun parse(vararg kv: String): PlanLimits? {
        val h = headersOf(*kv)
        return PlanLimitsParser.fromHeaders({ h[it] }, now)
    }

    @Test
    fun readsBothWindowsFromCodexHeaders() {
        val l = parse(
            "x-codex-primary-used-percent", "42.4",
            "x-codex-primary-window-minutes", "300",
            "x-codex-primary-reset-after-seconds", "7200",
            "X-Codex-Secondary-Used-Percent", "18",
            "x-codex-secondary-window-minutes", "10080",
            "x-codex-secondary-reset-after-seconds", "345600",
        )!!
        assertEquals(now, l.seenAt)
        assertEquals(42, l.fiveHour!!.percent(now))
        assertEquals(now + 7_200_000, l.fiveHour!!.resetsAt)
        assertEquals(18, l.weekly!!.percent(now))
        assertEquals(10080, l.weekly!!.windowMinutes)
    }

    @Test
    fun resetAtIsEpochSeconds() {
        val l = parse("x-codex-primary-used-percent", "5", "x-codex-primary-reset-at", "1800003600")!!
        assertEquals(1_800_003_600_000L, l.primary!!.resetsAt)
    }

    @Test
    fun noHeadersOrGarbageGiveNothing() {
        assertNull(parse("x-ratelimit-remaining-requests", "10"))
        assertNull(parse("x-codex-primary-used-percent", "lots"))
        assertNull(parse("x-codex-primary-used-percent", "-3"))
        // A window without its used share is not shown.
        assertNull(parse("x-codex-primary-window-minutes", "300"))
    }

    @Test
    fun aWeekOnlyPrimaryIsTheWeeklyWindow() {
        val l = parse("x-codex-primary-used-percent", "60", "x-codex-primary-window-minutes", "10080")!!
        assertNull(l.fiveHour)
        assertEquals(60, l.weekly!!.percent(now))
    }

    @Test
    fun windowsWithoutLengthsArePrimaryShortSecondaryLong() {
        val l = parse("x-codex-primary-used-percent", "1", "x-codex-secondary-used-percent", "2")!!
        assertSame(l.primary, l.fiveHour)
        assertSame(l.secondary, l.weekly)
    }

    @Test
    fun aPassedResetCountsAsZeroAndPercentIsClamped() {
        assertEquals(0, LimitWindow(80.0, 300, now - 1).percent(now))
        assertEquals(100, LimitWindow(140.0).percent(now))
    }

    @Test
    fun jsonRoundTrip() {
        val l = parse(
            "x-codex-primary-used-percent", "42.5", "x-codex-primary-window-minutes", "300", "x-codex-primary-reset-after-seconds", "60",
            "x-codex-secondary-used-percent", "18",
        )!!
        assertEquals(l, PlanLimitsParser.fromJson(PlanLimitsParser.toJson(l)))
        assertNull(PlanLimitsParser.fromJson("not json"))
        assertNull(PlanLimitsParser.fromJson("{}"))
    }

    @Test
    fun feedKeepsTheNewest() {
        val newer = PlanLimits(LimitWindow(10.0), null, now)
        val older = PlanLimits(LimitWindow(90.0), null, now - 1000)
        PlanLimitsFeed.offer(newer)
        PlanLimitsFeed.offer(older)
        assertSame(newer, PlanLimitsFeed.latest.value)
        PlanLimitsFeed.clear()
        assertNull(PlanLimitsFeed.latest.value)
    }

    @Test
    fun linesReadAsTheOwnerAskedInKorean() {
        Lang.korean = true
        val w = LimitWindow(42.0, 300, now + 2 * 3_600_000)
        assertEquals("5시간 42% · 2시간 뒤 초기화", PlanLimitsText.line(PlanLimitsText.fiveHourLabel(), w, now))
        val week = LimitWindow(18.0, 10080, now + 4 * 86_400_000L)
        assertEquals("이번 주 18% · 4일 뒤 초기화", PlanLimitsText.line(PlanLimitsText.weeklyLabel(), week, now))
        assertEquals("35분 뒤 초기화", PlanLimitsText.resetIn(now + 35 * 60_000, now))
        assertEquals("5시간 42%", PlanLimitsText.line("5시간", LimitWindow(42.0), now))
        assertEquals("3분 전 기준", PlanLimitsText.asOf(now - 3 * 60_000, now))
        assertNotNull(PlanLimitsText.EMPTY)
        Lang.korean = false
        assertEquals("This week 18% · resets in 4 days", PlanLimitsText.line(PlanLimitsText.weeklyLabel(), week, now))
    }
}
