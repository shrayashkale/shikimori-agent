package com.phoneuse.routine

import com.phoneuse.i18n.tr
import java.time.DayOfWeek

/**
 * The routine screen's "틀에서 시작하기": a few fill-in starts, one per trigger the engine runs on its own. Each asks
 * only for the trigger's one detail and what to do, then becomes a [RoutineDraft] for the builder to review and
 * save; no model call. The calendar trigger (before_event) is left to the builder: it needs no detail but a
 * calendar permission the user should meet there.
 */
enum class RoutineTemplate(private val en: String, private val ko: String, private val hintEn: String, private val hintKo: String) {
    AT_TIME("At a set time", "정해진 시간에", "Time and days", "시간·요일"),
    ARRIVE("When I arrive", "어딘가 도착하면", "A place", "장소"),
    NOTIFICATION("When a notification comes", "알림이 오면", "An app or a word", "앱이나 단어"),
    DEVICE("When I connect", "연결하면", "Charger, earphones…", "충전기·이어폰…"),
    ;

    val label: String get() = tr(en, ko)
    val hint: String get() = tr(hintEn, hintKo)
}

/** What a template asks for; only the fields of the chosen template are read. */
data class TemplateFill(
    val hour: Int = 8,
    val minute: Int = 0,
    val days: Set<DayOfWeek> = emptySet(),
    val place: String = "",
    val edge: PlaceEdge = PlaceEdge.ENTER,
    /** The app's package when the typed words name an installed app, else the words are a keyword. */
    val notifPackage: String? = null,
    val notifWords: String = "",
    val deviceKind: DeviceKind = DeviceKind.CHARGER_CONNECTED,
    val todo: String = "",
)

object RoutineTemplates {
    /** The first thing still to fill in, in plain words, or null when the draft can open. */
    fun missing(t: RoutineTemplate, f: TemplateFill): String? {
        when (t) {
            RoutineTemplate.AT_TIME -> if (f.hour !in 0..23 || f.minute !in 0..59) return tr("Enter a time like 07:30", "07:30처럼 시간을 적어 주세요")
            RoutineTemplate.ARRIVE -> if (f.place.isBlank()) return tr("Name the place", "장소를 적어 주세요")
            RoutineTemplate.NOTIFICATION -> if (f.notifPackage.isNullOrBlank() && f.notifWords.isBlank()) {
                return tr("Enter an app or a word in the notification", "앱 이름이나 알림에 들어갈 말을 적어 주세요")
            }
            RoutineTemplate.DEVICE -> Unit
        }
        if (f.todo.isBlank()) return tr("Write what to do", "할 일을 적어 주세요")
        if (f.todo.trim().length > Routine.MAX_PROMPT) return tr("What to do can be at most ${Routine.MAX_PROMPT} characters", "할 일은 ${Routine.MAX_PROMPT}자까지 쓸 수 있어요")
        return null
    }

    /**
     * The draft the builder opens with: the trigger as filled in and an "ask" action with the user's words. A
     * place goes by name only; the builder looks it up (place memories, then the map) as it opens.
     */
    fun draft(t: RoutineTemplate, f: TemplateFill): RoutineDraft {
        val base = RoutineDraft(action = ActionKind.ASK, prompt = f.todo.trim())
        return when (t) {
            RoutineTemplate.AT_TIME -> base.copy(trigger = TriggerKind.TIME, hour = f.hour, minute = f.minute, timeDays = f.days)
            RoutineTemplate.ARRIVE -> base.copy(trigger = TriggerKind.PLACE, placeName = f.place.trim(), lat = null, lng = null, edge = f.edge)
            RoutineTemplate.NOTIFICATION -> {
                val pkg = f.notifPackage?.trim().orEmpty()
                base.copy(trigger = TriggerKind.NOTIFICATION, notifPackage = pkg, notifKeyword = if (pkg.isEmpty()) f.notifWords.trim() else "")
            }
            RoutineTemplate.DEVICE -> base.copy(trigger = TriggerKind.DEVICE, deviceKind = f.deviceKind)
        }
    }

    /**
     * The installed app [words] name, as a package: an exact label match (case and spaces ignored) first, then
     * the one app whose label contains it. Null when none or several do, so the words stay a keyword.
     */
    fun matchApp(words: String, apps: List<Pair<String, String>>): String? {
        val w = norm(words)
        if (w.length < 2) return null
        apps.firstOrNull { norm(it.first) == w }?.let { return it.second }
        return apps.filter { norm(it.first).contains(w) }.singleOrNull()?.second
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("\\s+"), "")

    /** "07:30" or "7:30"; null when it is not a time. */
    fun parseClock(s: String): Pair<Int, Int>? {
        val m = Regex("""([01]?\d|2[0-3]):([0-5]\d)""").matchEntire(s.trim()) ?: return null
        return m.groupValues[1].toInt() to m.groupValues[2].toInt()
    }
}
