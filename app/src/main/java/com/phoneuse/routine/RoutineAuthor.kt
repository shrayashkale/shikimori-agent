package com.phoneuse.routine

import com.phoneuse.i18n.Lang
import com.phoneuse.i18n.tr
import com.phoneuse.model.InputItem
import com.phoneuse.model.ModelClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/** What one drafting call gave: a draft to show and edit, or a plain-language reason it did not work. */
sealed interface AuthoredDraft {
    /** [note] is the model's one-line explanation ("주말은 뺐어요"); [placeToFind] is a place named but not located yet. */
    data class Ok(val draft: RoutineDraft, val note: String?, val placeToFind: String?) : AuthoredDraft

    /** [message] is for the user; [detail] is the validator's own reason, fed back to the model on a retry. */
    data class Invalid(val message: String, val detail: String) : AuthoredDraft
}

/**
 * Routine drafting with the user's model: the user says what they want in their own words ("출근길에 날씨랑 오늘
 * 일정 알려주고 지하철 도착시간 확인해줘"), the model answers with routine JSON (the [RoutineJson] shape), and the
 * app checks it with the same parser as make_routine (fromModel = true, so it can never turn on "확인 없이
 * 보내기"). Refining sends the current draft back with what the user added ("주말엔 빼줘"). Nothing is saved here.
 */
object RoutineAuthor {
    /** One attempt plus one repair attempt with the validator's reason. */
    const val ATTEMPTS = 2
    const val MAX_REQUEST = 600
    const val MAX_NOTE = 140

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** The routine object the model answers with (the [RoutineJson] shape); shared with [RoutineSuggester]. */
    internal val ROUTINE_SHAPE: String = """
        {
           "title": "<at most 40 characters>",
           "trigger": {"type":"time","hour":0-23,"minute":0-59,"days"?:["mon".."sun"]}   (no days = every day)
                    | {"type":"place","name":"<place as the user calls it, e.g. 회사>","on":"enter"|"exit","radius_m"?:150-5000}
                    | {"type":"notification","package"?:"<android package>","keyword"?:"<word in the notification>"}  (at least one)
                    | {"type":"device","kind":"charger"|"bluetooth"|"headset"|"wifi","detail"?:"<device or Wi-Fi name>"}
                    | {"type":"before_event","minutes":1-1440}   (before calendar events that have a location),
           "conditions"?: {"days"?:["mon".."sun"],"time_from"?:"HH:mm","time_to"?:"HH:mm","only_when_unlocked"?:bool,
                           "cooldown_min"?:0-10080 (default 60; 1440 = once a day)},
           "action": {"type":"ask","prompt":"<what the agent does each run, at most 1000 characters>",
                      "needs_device":<true if it must open or operate other apps, false if answering is enough>,
                      "steps":[{"text":"<short step>","device":<true if this step operates an app>}]  (2-6 steps)}
                   | {"type":"notify","text":"<fixed notification text>"}
                   | {"type":"open_app","package":"<android package>","name"?:"<app name>"}
         }
    """.trimIndent()

    /** [text] with every line after the first indented to sit inside a trimIndent template. */
    internal fun indented(text: String): String = text.replace("\n", "\n        ")

    val INSTRUCTIONS: String get() = """
        You design phone automations ("routines") for OpenPhoneUse, an AI agent that operates the user's Android phone.
        The user describes what they want in their own words. Turn it into the best routine you can: pick the trigger
        that really matches their intent, a short clear name, and an "ask" action whose prompt tells the agent exactly
        what to do each time (what to check, in which apps if it matters, and how to report back), split into short steps.
        Prefer one agent request ("ask") over a bare notification unless the user only wants a fixed reminder text.
        If the user refines an existing draft, change only what they asked for and keep the rest.

        Answer with JSON only, no prose and no code fence:
        {"routine": ${indented(ROUTINE_SHAPE)},
         "note": "<one short sentence telling the user what you made or changed, at most 120 characters>"}

        Write title, prompt, steps and note in ${Lang.name}. For a time trigger put the days in trigger.days
        (weekdays = mon..fri). Leave out place coordinates; the app finds the place by name. Never make a routine that
        pays, transfers money, buys, deletes data or signs in; sending a message is fine because the app always asks
        the user to confirm it. If the request is too vague, still make a sensible draft and say in the note what to adjust.
    """.trimIndent()

    /**
     * The request: what the user said so far ([requests], oldest first), today's date and time for "tomorrow" and
     * "weekdays", and the [current] draft as routine JSON when refining.
     */
    fun input(requests: List<String>, current: JsonObject?, now: ZonedDateTime, repair: String? = null): List<InputItem> {
        val said = requests.map { it.trim().take(MAX_REQUEST) }.filter { it.isNotEmpty() }
        val text = buildString {
            append("Now: ").append(now.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)).append(' ')
            append(now.toLocalDate()).append(' ').append(RoutineJson.clockText(now.toLocalTime())).append('\n')
            if (current != null) {
                append("Current draft:\n").append(current.toString()).append('\n')
                append("The user wants to change it: ").append(said.lastOrNull().orEmpty()).append('\n')
                if (said.size > 1) append("Earlier requests: ").append(said.dropLast(1).joinToString(" / ")).append('\n')
            } else {
                append("The user wants: ").append(said.joinToString(" / ")).append('\n')
            }
            if (repair != null) append("Your previous answer could not be used: ").append(repair).append(". Fix it and answer with the JSON again.\n")
            append("Answer with the JSON.")
        }
        return listOf(InputItem.UserText(text))
    }

    /**
     * Reads the model's answer: `{"routine": {...}, "note"}` or a bare routine, also inside a ```json fence. A place
     * without coordinates becomes a draft with the place named but not picked ([AuthoredDraft.Ok.placeToFind]).
     * [base] is the draft being refined: a saved routine keeps its id, state and the user-only switches.
     */
    fun parse(text: String?, requests: List<String>, base: RoutineDraft? = null): AuthoredDraft {
        val root = jsonObjectIn(text) ?: return invalid("the answer was not a JSON object")
        val routineJson = (root["routine"] as? JsonObject) ?: root.takeIf { "trigger" in it || "action" in it }
            ?: return invalid("no \"routine\" object")
        val note = (root["note"] as? JsonPrimitive)?.contentOrNull?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_NOTE)?.takeIf { it.isNotEmpty() }

        // A place by name only: fill 0,0 for the parser, then leave it unpicked in the draft.
        val trigger = routineJson["trigger"] as? JsonObject
        val placeByName = trigger != null && (trigger["type"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase() == "place" &&
            ((trigger["lat"] as? JsonPrimitive)?.doubleOrNull == null || (trigger["lng"] as? JsonPrimitive)?.doubleOrNull == null)
        val checkable = if (placeByName) {
            JsonObject(routineJson + ("trigger" to JsonObject(trigger!! + mapOf("lat" to JsonPrimitive(0.0), "lng" to JsonPrimitive(0.0)))))
        } else {
            routineJson
        }
        val sentence = requests.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ").take(300).ifEmpty { null }
        val parsed = when (val p = RoutineJson.parse(checkable, fromModel = true)) {
            is RoutineParse.Ok -> p.routine
            is RoutineParse.Error -> return invalid(p.reason)
        }
        val old = base?.base
        val merged = if (old != null) {
            // Refining a saved routine: the model's content, the saved routine's identity and user-only switches.
            old.copy(title = parsed.title, trigger = parsed.trigger, conditions = parsed.conditions, action = parsed.action, sentence = sentence ?: old.sentence)
        } else {
            parsed.copy(sentence = sentence)
        }
        // The draft's base carries the conditions the builder has no control for (a time window, custom days).
        var draft = RoutineDraft.from(merged)
        var placeToFind: String? = null
        if (placeByName) {
            val name = (merged.trigger as Trigger.Place).name
            // The draft being refined may already have this place picked: keep it rather than ask again.
            val kept = base?.takeIf { it.trigger == TriggerKind.PLACE && it.hasPlace && it.placeName.trim() == name.trim() }
            draft = if (kept != null) draft.copy(lat = kept.lat, lng = kept.lng) else draft.copy(lat = null, lng = null).also { placeToFind = name }
        }
        return AuthoredDraft.Ok(draft, note, placeToFind)
    }

    /**
     * Drafts with [model] (the caller's options and timeout): up to [ATTEMPTS] calls, the second one told why the
     * first answer could not be used. Model and network errors are thrown to the caller.
     */
    suspend fun draft(model: ModelClient, requests: List<String>, base: RoutineDraft?, now: ZonedDateTime): AuthoredDraft {
        val current = base?.takeIf { it.hasSomethingToDo }?.toModelJson()
        var last: AuthoredDraft.Invalid? = null
        repeat(ATTEMPTS) {
            val turn = model.next(INSTRUCTIONS, input(requests, current, now, last?.detail), emptyList())
            when (val r = parse(turn.text, requests, base)) {
                is AuthoredDraft.Ok -> return r
                is AuthoredDraft.Invalid -> last = r
            }
        }
        return last ?: invalid("no answer")
    }

    /** The plain-language failure; the validator's reason stays out of sight (it goes back to the model only). */
    private fun invalid(detail: String) = AuthoredDraft.Invalid(
        tr(
            "Couldn't turn that into a routine. Try saying it a little differently, or tap Try again.",
            "루틴으로 잘 만들지 못했어요. 조금 다르게 말해 보거나 다시 시도해 주세요.",
        ),
        detail,
    )

    /** The first `{…}` object in [text], also inside a code fence; null when there is none or it does not parse. */
    internal fun jsonObjectIn(text: String?): JsonObject? {
        val raw = text?.trim().orEmpty()
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val element: JsonElement = try {
            json.parseToJsonElement(raw.substring(start, end + 1))
        } catch (e: Exception) {
            return null
        }
        return element as? JsonObject
    }
}
