package com.phoneuse.routine

import com.phoneuse.i18n.Lang
import com.phoneuse.model.InputItem
import com.phoneuse.memory.safeToRecall
import com.phoneuse.model.ModelClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * What the suggestions are based on: the few things the app already sends the model in chat. [memories] are
 * confirmed memories that pass the secret check (about the user, habits and places; never people or app tips),
 * [routines] the user's routines as "title · when", [topics] recent conversation titles. Trimmed by [RoutineSuggester].
 */
data class SuggestSignals(
    val memories: List<String> = emptyList(),
    val routines: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = memories.isEmpty() && routines.isEmpty() && topics.isEmpty()
}

/** One suggestion: a draft for the builder and the model's one-line reason ("퇴근 후 운동 습관이 있어서"). */
data class RoutineSuggestion(val draft: RoutineDraft, val why: String?, val placeToFind: String?) {
    val title: String get() = draft.title
}

/**
 * "맞춤 루틴 추천": one call to the user's model (low effort, the caller's options) for [COUNT] routines that fit
 * [SuggestSignals]. Only when the user taps "추천 받기", never on its own. Each suggestion is checked by the same
 * parser as AI drafting (fromModel = true), and the user still reviews it in the builder before anything is saved.
 */
object RoutineSuggester {
    const val COUNT = 3
    const val MAX_MEMORIES = 10
    const val MAX_ROUTINES = 10
    const val MAX_TOPICS = 8
    const val MAX_LINE = 100
    const val MAX_WHY = 80

    val INSTRUCTIONS: String get() = """
        You suggest phone automations ("routines") for OpenPhoneUse, an AI agent that operates the user's Android phone.
        From what is known about the user (below), suggest exactly $COUNT different, genuinely useful routines they do
        not already have. Each routine must have a fitting trigger and an "ask" action whose prompt tells the agent
        exactly what to do each time, split into short steps. Keep them simple and everyday. If little is known, suggest
        common helpful routines (a morning briefing, a reminder when charging at night, sorting delivery notifications).

        Answer with JSON only, no prose and no code fence:
        {"suggestions": [{"routine": ${RoutineAuthor.indented(RoutineAuthor.ROUTINE_SHAPE)},
                          "why": "<why this fits the user, at most 60 characters>"}, ...]}

        Write title, prompt, steps and why in ${Lang.name}. Leave out place coordinates; name places as the user does.
        Never suggest a routine that pays, transfers money, buys, deletes data, signs in or sends messages on its own.
    """.trimIndent()

    /**
     * The signals from what the app has: [memories] only when memory is on ([memoryOn]), only confirmed ones that
     * pass the secret check, and only about the user, habits and places; routine titles with their "when"; recent
     * conversation titles, newest first, without the routines' own result conversations.
     */
    fun signals(
        memories: List<com.phoneuse.memory.Memory>,
        memoryOn: Boolean,
        routines: List<Routine>,
        conversations: List<com.phoneuse.chat.Conversation>,
    ): SuggestSignals = SuggestSignals(
        memories = if (!memoryOn) emptyList() else memories.asSequence()
            .filter { it.kind in MEMORY_KINDS && it.safeToRecall() }
            .sortedByDescending { it.updatedAt }.map { it.text }.take(MAX_MEMORIES).toList(),
        routines = routines.take(MAX_ROUTINES).map { "${it.title} · ${RoutineText.whenText(it.trigger)}" },
        topics = conversations.asSequence()
            .filter { c -> c.title.isNotBlank() && ROUTINE_CHAT_PREFIXES.none { c.title.startsWith(it) } }
            .sortedByDescending { it.updatedAt }.map { it.title }.take(MAX_TOPICS).toList(),
    )

    private val MEMORY_KINDS = setOf(com.phoneuse.memory.MemoryKind.ME, com.phoneuse.memory.MemoryKind.HABIT, com.phoneuse.memory.MemoryKind.PLACE)

    /** A routine's result conversation is titled "루틴 · …" / "Routine · …" (RoutineSystem). */
    private val ROUTINE_CHAT_PREFIXES = listOf("루틴 · ", "Routine · ")

    private fun line(s: String) = s.replace(Regex("\\s+"), " ").trim().take(MAX_LINE)

    /** The request: the date (for sensible times) and the trimmed signals, nothing else. */
    fun input(signals: SuggestSignals, now: ZonedDateTime): List<InputItem> {
        val text = buildString {
            append("Now: ").append(now.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)).append(' ')
            append(now.toLocalDate()).append(' ').append(RoutineJson.clockText(now.toLocalTime())).append('\n')
            fun section(name: String, items: List<String>, max: Int) {
                val kept = items.map(::line).filter { it.isNotEmpty() }.distinct().take(max)
                if (kept.isEmpty()) return
                append(name).append(":\n")
                for (k in kept) append("- ").append(k).append('\n')
            }
            section("About the user", signals.memories, MAX_MEMORIES)
            section("Routines they already have", signals.routines, MAX_ROUTINES)
            section("Recent conversation topics", signals.topics, MAX_TOPICS)
            if (signals.isEmpty) append("Nothing is known about the user yet.\n")
            append("Answer with the JSON.")
        }
        return listOf(InputItem.UserText(text))
    }

    /**
     * The usable suggestions in the model's answer, at most [COUNT], each checked like a drafted routine; one
     * that does not parse is dropped, as is one titled like an existing routine ([existingTitles]) or another.
     */
    fun parse(text: String?, existingTitles: Collection<String> = emptyList()): List<RoutineSuggestion> {
        val root = RoutineAuthor.jsonObjectIn(text) ?: return emptyList()
        val list = root["suggestions"] as? JsonArray ?: return emptyList()
        val seen = existingTitles.map { it.trim().lowercase() }.toMutableSet()
        val out = mutableListOf<RoutineSuggestion>()
        for (item in list) {
            val o = item as? JsonObject ?: continue
            val routine = o["routine"] as? JsonObject ?: continue
            val ok = RoutineAuthor.parse(routine.toString(), emptyList()) as? AuthoredDraft.Ok ?: continue
            if (ok.draft.action != ActionKind.ASK || ok.draft.sendWithoutConfirm) continue
            if (!seen.add(ok.draft.title.trim().lowercase())) continue
            val why = (o["why"] as? JsonPrimitive)?.contentOrNull?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_WHY)?.takeIf { it.isNotEmpty() }
            out += RoutineSuggestion(ok.draft, why, ok.placeToFind)
            if (out.size == COUNT) break
        }
        return out
    }

    /** One model call; model and network errors are thrown to the caller. */
    suspend fun suggest(model: ModelClient, signals: SuggestSignals, existingTitles: Collection<String>, now: ZonedDateTime): List<RoutineSuggestion> {
        val turn = model.next(INSTRUCTIONS, input(signals, now), emptyList())
        return parse(turn.text, existingTitles)
    }
}
