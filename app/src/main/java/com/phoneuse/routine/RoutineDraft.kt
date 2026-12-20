package com.phoneuse.routine

import com.phoneuse.i18n.tr
import java.time.DayOfWeek

/** The builder's "언제" chips (board RoutineBuilder). */
enum class TriggerKind(private val en: String, private val ko: String) {
    TIME("Time", "시간"),
    PLACE("Place", "장소"),
    NOTIFICATION("On notification", "알림이 오면"),
    DEVICE("Charger, earphones, car", "충전·이어폰·차"),
    BEFORE_EVENT("Before event", "일정 전");

    val label: String get() = tr(en, ko)
}

/** The builder's "할 일" kinds. */
enum class ActionKind(private val en: String, private val ko: String) {
    ASK("Ask", "부탁하기"),
    NOTIFY("Notify only", "알림만"),
    OPEN_APP("Open app", "앱 열기");

    val label: String get() = tr(en, ko)
}

/**
 * What the routine builder edits: every trigger's fields at once, so switching chips keeps what was typed, and
 * a place may still be unpicked. [toRoutine] checks it with the same rules as routine JSON. Editing a stored
 * routine keeps its id, state and the conditions the builder has no control for.
 */
data class RoutineDraft(
    val title: String = "",
    val trigger: TriggerKind = TriggerKind.TIME,
    val hour: Int = 8,
    val minute: Int = 0,
    /** The time box as typed, when it differs from [hour]:[minute] (null = in step). See [parseTime]. */
    val timeText: String? = null,
    val timeDays: Set<DayOfWeek> = emptySet(),
    val placeName: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val radiusM: Int = Routine.DEFAULT_RADIUS_M,
    val edge: PlaceEdge = PlaceEdge.ENTER,
    val notifPackage: String = "",
    val notifKeyword: String = "",
    val deviceKind: DeviceKind = DeviceKind.CHARGER_CONNECTED,
    val deviceDetail: String = "",
    val eventMinutes: Int = 60,
    val weekdaysOnly: Boolean = false,
    /** Minutes before a trigger may run it again: 0 = every time, [Conditions.ONCE_A_DAY] = once a day. */
    val cooldownMin: Int = Conditions.DEFAULT_COOLDOWN_MIN,
    val onlyUnlocked: Boolean = false,
    val action: ActionKind = ActionKind.ASK,
    val prompt: String = "",
    /**
     * On by default: a new "ask" routine may operate apps, so it waits for an unlock instead of running on a
     * locked phone. The user turns it off for routines that only answer (like the model's needs_device default).
     */
    val needsDevice: Boolean = true,
    val steps: List<RoutineStep> = emptyList(),
    val notifyText: String = "",
    val appPackage: String = "",
    val appLabel: String = "",
    val sendWithoutConfirm: Boolean = false,
    val sendTo: String = "",
    val sendBody: String = "",
    val sentence: String? = null,
    val base: Routine? = null,
) {
    val hasPlace: Boolean get() = lat != null && lng != null

    /** The trigger as typed, without checks; an unpicked place has 0,0 (see [toModelJson]). */
    private fun sketchTrigger(): Trigger = when (trigger) {
        TriggerKind.TIME -> Trigger.Time(hour, minute, timeDays)
        TriggerKind.PLACE -> Trigger.Place(placeName.trim().ifEmpty { tr("Place", "장소") }, lat ?: 0.0, lng ?: 0.0, radiusM, edge)
        TriggerKind.NOTIFICATION -> Trigger.Notification(notifPackage.trim().ifEmpty { null }, notifKeyword.trim().ifEmpty { null })
        TriggerKind.DEVICE -> Trigger.Device(deviceKind, deviceDetail.trim().ifEmpty { null })
        TriggerKind.BEFORE_EVENT -> Trigger.BeforeEvent(eventMinutes)
    }

    /**
     * What an "ask" routine sends the agent: the typed request, or, when only steps are there (a draft whose
     * request box was left empty), the steps as one request, so a step list alone is never an empty prompt.
     */
    val effectivePrompt: String
        get() = prompt.trim().ifEmpty { steps.joinToString(". ") { it.text.trim() }.trim() }

    private fun sketchAction(): RoutineAction = when (action) {
        ActionKind.ASK -> RoutineAction.Ask(effectivePrompt, needsDevice || steps.any { it.device }, steps)
        ActionKind.NOTIFY -> RoutineAction.Notify(notifyText.trim())
        ActionKind.OPEN_APP -> RoutineAction.OpenApp(appPackage.trim(), appLabel.trim().ifEmpty { null })
    }

    /** The routine as typed, without checks (for [toRoutine] and for showing the model the current draft). */
    private fun sketch(): Routine {
        val t = sketchTrigger()
        val a = sketchAction()
        val skipConfirm = sendWithoutConfirm && action == ActionKind.ASK
        val old = base?.conditions ?: Conditions()
        val conditions = old.copy(
            days = if (weekdaysOnly) WEEKDAYS else old.days?.takeIf { it != WEEKDAYS },
            onlyWhenUnlocked = onlyUnlocked,
            cooldownMin = cooldownMin,
        )
        return (base ?: Routine(title = "", trigger = t, action = a)).copy(
            title = title.trim().ifEmpty { defaultTitle(t, a) },
            trigger = t,
            conditions = conditions,
            action = a,
            sendWithoutConfirm = skipConfirm,
            sendTo = sendTo.trim().takeIf { skipConfirm },
            sendBody = sendBody.trim().takeIf { skipConfirm },
            sentence = sentence ?: base?.sentence,
        )
    }

    /**
     * The first thing the user still has to fill in, in plain words (never a JSON field name), or null when
     * the draft is complete enough to check. A new routine starts with nothing to do, so this is what
     * [한 번 해보기] and [루틴 저장] say instead of the JSON validator's "action.prompt is empty".
     */
    fun missing(): String? {
        if (trigger == TriggerKind.TIME && timeText != null && parseTime(timeText) == null) {
            return tr("Enter the time like 07:30", "시간을 07:30처럼 적어 주세요")
        }
        if (trigger == TriggerKind.PLACE && !hasPlace) return tr("Pick a place", "장소를 골라 주세요")
        if (trigger == TriggerKind.NOTIFICATION && notifPackage.isBlank() && notifKeyword.isBlank()) {
            return tr("Choose which app's notifications, or a word they contain", "어떤 앱의 알림인지, 또는 알림에 들어 있는 말을 정해 주세요")
        }
        if (title.trim().length > Routine.MAX_TITLE) return tr("The name can be at most ${Routine.MAX_TITLE} characters", "이름은 ${Routine.MAX_TITLE}자까지 쓸 수 있어요")
        when (action) {
            ActionKind.ASK -> {
                if (effectivePrompt.isEmpty()) return tr("Write what the routine should do first", "할 일을 먼저 적어 주세요")
                if (effectivePrompt.length > Routine.MAX_PROMPT) return tr("What to do can be at most ${Routine.MAX_PROMPT} characters", "할 일은 ${Routine.MAX_PROMPT}자까지 쓸 수 있어요")
            }
            ActionKind.NOTIFY -> if (notifyText.isBlank()) return tr("Write the notification text", "알림으로 보낼 내용을 적어 주세요")
            ActionKind.OPEN_APP -> if (appPackage.isBlank()) return tr("Choose the app to open", "열 앱을 골라 주세요")
        }
        if (sendWithoutConfirm && action == ActionKind.ASK && (sendTo.isBlank() || sendBody.isBlank())) {
            return tr("To send without confirming, enter a recipient and a message", "확인 없이 보내려면 받는 사람과 보낼 내용을 적어 주세요")
        }
        return null
    }

    /** Whether there is anything to try or save yet (the buttons stay off on an empty new routine). */
    val hasSomethingToDo: Boolean
        get() = when (action) {
            ActionKind.ASK -> effectivePrompt.isNotEmpty()
            ActionKind.NOTIFY -> notifyText.isNotBlank()
            ActionKind.OPEN_APP -> appPackage.isNotBlank()
        }

    fun toRoutine(): RoutineParse {
        missing()?.let { return RoutineParse.Error(it) }
        // The same checks as routine JSON (radius, package names, lengths…), then the stored fields back.
        return when (val checked = RoutineJson.parse(RoutineJson.encode(sketch()), fromModel = false)) {
            is RoutineParse.Ok -> RoutineParse.Ok(checked.routine)
            is RoutineParse.Error -> RoutineParse.Error(
                tr("Some of this routine's settings can't be used. Check them and try again", "루틴 설정 중에 쓸 수 없는 값이 있어요. 확인하고 다시 시도해 주세요"),
            )
        }
    }

    /**
     * The draft as routine JSON for the model to refine ("주말엔 빼줘"): what the user sees, unchecked. A place
     * not picked yet goes by name only, without coordinates.
     */
    fun toModelJson(): kotlinx.serialization.json.JsonObject {
        val o = RoutineJson.encode(sketch(), forModel = true)
        if (trigger != TriggerKind.PLACE || hasPlace) return o
        val t = (o["trigger"] as kotlinx.serialization.json.JsonObject).filterKeys { it != "lat" && it != "lng" }
        return kotlinx.serialization.json.JsonObject(o + ("trigger" to kotlinx.serialization.json.JsonObject(t)))
    }

    /** The time box changed: [hour]/[minute] follow it when it is a time, [missing] says so when it is not. */
    fun withTimeText(text: String): RoutineDraft {
        val t = parseTime(text) ?: return copy(timeText = text)
        return copy(hour = t.first, minute = t.second, timeText = null)
    }

    companion object {
        private val CLOCK = Regex("""([01]?\d|2[0-3]):([0-5]\d)""")
        private val KOREAN = Regex("""([01]?\d|2[0-3])\s*시(?:\s*([0-5]?\d)\s*분)?""")

        /** "7:30", "07:30", "7시", "7시 30분" as hour and minute; null when it is not a time. */
        fun parseTime(text: String): Pair<Int, Int>? {
            val s = text.trim()
            CLOCK.matchEntire(s)?.let { return it.groupValues[1].toInt() to it.groupValues[2].toInt() }
            KOREAN.matchEntire(s)?.let { return it.groupValues[1].toInt() to (it.groupValues[2].toIntOrNull() ?: 0) }
            return null
        }

        val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

        fun from(r: Routine): RoutineDraft {
            var d = RoutineDraft(
                title = r.title,
                weekdaysOnly = r.conditions.days == WEEKDAYS,
                cooldownMin = r.conditions.cooldownMin,
                onlyUnlocked = r.conditions.onlyWhenUnlocked,
                sendWithoutConfirm = r.sendWithoutConfirm,
                sendTo = r.sendTo.orEmpty(),
                sendBody = r.sendBody.orEmpty(),
                sentence = r.sentence,
                base = r,
            )
            d = when (val t = r.trigger) {
                is Trigger.Time -> d.copy(trigger = TriggerKind.TIME, hour = t.hour, minute = t.minute, timeDays = t.days)
                is Trigger.Place -> d.copy(trigger = TriggerKind.PLACE, placeName = t.name, lat = t.lat, lng = t.lng, radiusM = t.radiusM, edge = t.on)
                is Trigger.Notification -> d.copy(trigger = TriggerKind.NOTIFICATION, notifPackage = t.packageName.orEmpty(), notifKeyword = t.keyword.orEmpty())
                is Trigger.Device -> d.copy(trigger = TriggerKind.DEVICE, deviceKind = t.kind, deviceDetail = t.detail.orEmpty())
                is Trigger.BeforeEvent -> d.copy(trigger = TriggerKind.BEFORE_EVENT, eventMinutes = t.minutes)
            }
            return when (val a = r.action) {
                is RoutineAction.Ask -> d.copy(action = ActionKind.ASK, prompt = a.prompt, needsDevice = a.needsDevice, steps = a.steps)
                is RoutineAction.Notify -> d.copy(action = ActionKind.NOTIFY, notifyText = a.text)
                is RoutineAction.OpenApp -> d.copy(action = ActionKind.OPEN_APP, appPackage = a.packageName, appLabel = a.label.orEmpty())
            }
        }

        private fun defaultTitle(t: Trigger, a: RoutineAction): String = when (a) {
            is RoutineAction.Notify -> a.text
            is RoutineAction.OpenApp -> tr("Open ${a.label ?: "app"}", "${a.label ?: "앱"} 열기")
            is RoutineAction.Ask -> a.steps.firstOrNull()?.text ?: a.prompt
        }.ifBlank { RoutineText.whenText(t) }.take(Routine.MAX_TITLE)
    }
}
