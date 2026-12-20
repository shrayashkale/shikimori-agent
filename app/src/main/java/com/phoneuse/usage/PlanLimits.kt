package com.phoneuse.usage

import com.phoneuse.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import kotlin.math.roundToInt

/**
 * One rate-limit window of the ChatGPT plan: how much of it is used, how long it is, and when it starts over.
 * [resetsAt] is epoch milliseconds; null when the response did not say.
 */
data class LimitWindow(val usedPercent: Double, val windowMinutes: Int? = null, val resetsAt: Long? = null) {
    /** Used share, 0–100, as a whole number; 0 once [resetsAt] has passed (the window started over). */
    fun percent(now: Long): Int = if (resetsAt != null && resetsAt <= now) 0 else usedPercent.coerceIn(0.0, 100.0).roundToInt()
}

/** The plan's windows as the last response reported them, and when that was ([seenAt], epoch ms). */
data class PlanLimits(val primary: LimitWindow?, val secondary: LimitWindow?, val seenAt: Long) {
    /** A window shorter than a day is the short one; without a length, primary is short and secondary long. */
    private fun short(w: LimitWindow, isPrimary: Boolean): Boolean = w.windowMinutes?.let { it < DAY } ?: isPrimary

    /** The short window (ChatGPT: 5 hours). */
    val fiveHour: LimitWindow?
        get() = primary?.takeIf { short(it, true) } ?: secondary?.takeIf { short(it, false) }

    /** The long window (ChatGPT: a week). */
    val weekly: LimitWindow?
        get() = secondary?.takeIf { !short(it, false) && it !== fiveHour } ?: primary?.takeIf { !short(it, true) && it !== fiveHour }

    private companion object {
        const val DAY = 24 * 60
    }
}

/**
 * Reads the plan's limits from response headers. The ChatGPT/Codex backend reports them as
 * `x-codex-primary-used-percent`, `x-codex-primary-window-minutes` and `x-codex-primary-reset-after-seconds` (or
 * `-reset-at`, epoch seconds), and the same for `secondary`. Not every route sends them: anything missing or unreadable
 * gives null, never a guess.
 */
object PlanLimitsParser {
    private const val PREFIX = "x-codex-"

    fun fromHeaders(header: (String) -> String?, now: Long): PlanLimits? {
        val primary = window("primary", header, now)
        val secondary = window("secondary", header, now)
        if (primary == null && secondary == null) return null
        return PlanLimits(primary, secondary, now)
    }

    private fun window(name: String, header: (String) -> String?, now: Long): LimitWindow? {
        val p = "$PREFIX$name-"
        val used = header(p + "used-percent")?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        val minutes = header(p + "window-minutes")?.trim()?.toDoubleOrNull()?.takeIf { it > 0 }?.roundToInt()
        val after = header(p + "reset-after-seconds")?.trim()?.toDoubleOrNull()?.takeIf { it >= 0 }
        val at = header(p + "reset-at")?.trim()?.toDoubleOrNull()?.takeIf { it > 0 }
        val resets = when {
            after != null -> now + (after * 1000).toLong()
            at != null -> (at * 1000).toLong()
            else -> null
        }
        return LimitWindow(used, minutes, resets)
    }

    fun toJson(l: PlanLimits): String = buildJsonObject {
        put("seen", l.seenAt)
        l.primary?.let { put("primary", it.json()) }
        l.secondary?.let { put("secondary", it.json()) }
    }.toString()

    fun fromJson(s: String): PlanLimits? = try {
        val o = Json.parseToJsonElement(s).jsonObject
        val seen = (o["seen"] as? JsonPrimitive)?.longOrNull ?: 0L
        val p = (o["primary"] as? JsonObject)?.let(::window)
        val q = (o["secondary"] as? JsonObject)?.let(::window)
        if (p == null && q == null) null else PlanLimits(p, q, seen)
    } catch (e: Exception) {
        null
    }

    private fun LimitWindow.json() = buildJsonObject {
        put("used", usedPercent)
        windowMinutes?.let { put("minutes", it) }
        resetsAt?.let { put("resets", it) }
    }

    private fun window(o: JsonObject): LimitWindow? {
        val used = (o["used"] as? JsonPrimitive)?.doubleOrNull ?: return null
        return LimitWindow(used, (o["minutes"] as? JsonPrimitive)?.intOrNull, (o["resets"] as? JsonPrimitive)?.longOrNull)
    }
}

/**
 * The latest plan limits seen in this process, fed by the plan route's responses ([watching]) and seeded from
 * [UsageStore], which keeps the last ones across restarts.
 */
object PlanLimitsFeed {
    private val _latest = MutableStateFlow<PlanLimits?>(null)
    val latest: StateFlow<PlanLimits?> = _latest.asStateFlow()

    /** A newer report replaces the one shown; an older one (a restored copy arriving late) does not. */
    fun offer(l: PlanLimits) {
        while (true) {
            val cur = _latest.value
            if (cur != null && cur.seenAt > l.seenAt) return
            if (_latest.compareAndSet(cur, l)) return
        }
    }

    fun clear() {
        _latest.value = null
    }

    /** Reads every response's headers; a response without limits changes nothing. */
    val interceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        runCatching { PlanLimitsParser.fromHeaders({ response.header(it) }, System.currentTimeMillis()) }.getOrNull()?.let(::offer)
        response
    }

    /** [http] (same pool and dispatcher) also reading the plan's limits from each response, the WebSocket handshake too. */
    // An application interceptor: OkHttp skips network interceptors for WebSocket calls.
    fun watching(http: OkHttpClient): OkHttpClient = http.newBuilder().addInterceptor(interceptor).build()
}

/** How a window reads: "5시간 42% · 2시간 뒤 초기화". Pure, for tests. */
object PlanLimitsText {
    fun resetIn(resetsAt: Long?, now: Long): String? {
        resetsAt ?: return null
        val ms = resetsAt - now
        if (ms <= 0) return tr("Reset", "초기화됨")
        val minutes = (ms + 59_999) / 60_000
        return when {
            minutes < 60 -> tr("resets in $minutes min", "${minutes}분 뒤 초기화")
            minutes < 48 * 60 -> {
                val h = (minutes + 30) / 60
                tr("resets in $h h", "${h}시간 뒤 초기화")
            }
            else -> {
                val d = (minutes + 12 * 60) / (24 * 60)
                tr("resets in $d days", "${d}일 뒤 초기화")
            }
        }
    }

    fun line(label: String, w: LimitWindow, now: Long): String =
        listOfNotNull("$label ${w.percent(now)}%", resetIn(w.resetsAt, now)).joinToString(" · ")

    fun fiveHourLabel() = tr("5 hours", "5시간")
    fun weeklyLabel() = tr("This week", "이번 주")

    /** "3분 전 기준": when the numbers were reported. */
    fun asOf(seenAt: Long, now: Long): String {
        val minutes = ((now - seenAt).coerceAtLeast(0)) / 60_000
        return when {
            minutes < 1 -> tr("As of just now", "방금 기준")
            minutes < 60 -> tr("As of $minutes min ago", "${minutes}분 전 기준")
            minutes < 48 * 60 -> tr("As of ${minutes / 60} h ago", "${minutes / 60}시간 전 기준")
            else -> tr("As of ${minutes / (24 * 60)} days ago", "${minutes / (24 * 60)}일 전 기준")
        }
    }

    val EMPTY get() = tr("No usage info yet. It shows after your next chat.", "아직 사용량 정보가 없어요. 한 번 대화하면 보여요.")
}
