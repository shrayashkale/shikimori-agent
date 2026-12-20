// Ported from freefall (https://github.com/colonelpanic8/freefall, 96edb63), MIT, Copyright (c) 2026 Ivan Malison.
// See app/src/main/java/com/phoneuse/skydive/LICENSE-freefall.
package com.phoneuse.skydive

import com.phoneuse.i18n.tr
import com.phoneuse.skydive.auth.obj
import com.phoneuse.skydive.auth.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID
import kotlin.math.abs

enum class SessionPhase {
    CONNECTING,
    LISTENING,
    ACTING,
    THINKING,
}

enum class SessionOutcome {
    COMPLETED,
    CANCELLED,
    FAILED,
    UNKNOWN,
}

data class PhoneActionStep(
    val number: Int,
    val kind: String,
    val detail: String,
    val status: String,
    val durationMs: Long = 0L,
    val backend: String = "",
)

data class SessionProgress(
    val phase: SessionPhase,
    val statusLine: String,
    val latestReply: String? = null,
    val steps: List<PhoneActionStep> = emptyList(),
    val effects: Int = 0,
    /** Every reply of the session, oldest first (OpenPhoneUse keeps them in the conversation). */
    val replies: List<String> = emptyList(),
)

data class SessionResult(
    val outcome: SessionOutcome,
    val summary: String,
    val effects: Int,
    val steps: List<PhoneActionStep>,
    val latestReply: String? = null,
    val replies: List<String> = emptyList(),
)

/**
 * Runs one live Skydive session: stays open for spoken and typed follow-ups until the user,
 * the model (`hangup`), or the service ends it. Screen capture runs concurrently with command delivery.
 */
class SkydiveAgent(
    private val session: SkydiveSession,
    private val nanoTime: () -> Long = System::nanoTime,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val warn: (String) -> Unit = {},
) {
    private val control = Any()
    private val corrections = Channel<String>(Channel.UNLIMITED)
    private var execution: Job? = null

    @Volatile var isStopped = false
        private set

    @Volatile var revision = 0L
        private set

    private val steps = mutableListOf<PhoneActionStep>()
    var effects = 0
        private set

    private val inputSummary get() = if (effects == 1) "1 phone input" else "$effects phone inputs"
    private val idle get() = session.microphoneProblem?.let { tr("Watching the screen. $it", "화면 보는 중 · $it") } ?: tr("Listening and watching", "듣고 보는 중")
    private var uncertain = false
    private val acknowledged = mutableMapOf<String, JsonObject>()
    private val pending = mutableSetOf<String>()
    private var sentRevision = 0L
    private var checking = false
    private var unsupported = 0
    private var blocks = 0
    private var serviceLabels = 0
    private var answers = 0
    private var drawings = 0
    private var skippedDrawings = 0
    private val replies = mutableListOf<String>()
    private val latestReply get() = replies.lastOrNull()

    /** The service's label stands in for a reply until it draws one. Its updates replace it, until the user writes again. */
    private var labelIsLast = false
    private var startNanos = 0L
    /** When the last input went out, on the monotonic clock ([nanoTime]) in milliseconds. */
    private var lastInputMonoMillis = Long.MIN_VALUE

    /**
     * WebRTC's NTP time minus the monotonic clock ([nanoTime]). WebRTC fixes it once per process, and the monotonic
     * clock stops while the phone sleeps, so after a night it is hours behind the wall clock: comparing Skydive's
     * capture times with [currentTimeMillis] then called every frame stale, and no tap ran until the app was
     * reinstalled. Skydive's capture time is one of the frames we sent plus this offset, so it is found by matching
     * capture times against [SkydiveSession.sentFrameMillis] until one offset fits them all.
     */
    private var rtcOffsetMillis: Long? = null
    private var offsetCandidates: List<Long>? = null

    private fun monoMillis() = nanoTime() / 1_000_000

    /** Skydive's capture time of the frame it looked at, on the monotonic clock. */
    private fun captureMono(captureNtp: Long): Long {
        val rtc = captureNtp - NTP_EPOCH_MILLIS
        rtcOffsetMillis?.let { return rtc - it }
        val now = monoMillis()
        val frames = session.sentFrameMillis.filter { it <= now }
        // No record of frames: take WebRTC's clock to be the wall clock.
        if (frames.isEmpty()) return rtc - (currentTimeMillis() - now)
        val here = frames.map { rtc - it }
        val kept = offsetCandidates?.filter { k -> here.any { abs(it - k) <= OFFSET_MATCH_MS } }?.takeIf { it.isNotEmpty() } ?: here
        offsetCandidates = kept
        if (kept.size == 1 && rtcOffsetMillis == null) {
            rtcOffsetMillis = kept.single()
            warn("WebRTC's clock runs ${currentTimeMillis() - now - kept.single()} ms behind the wall clock")
        }
        // Until one offset is left, assume the newest frame it could be: a doubtful frame is not called stale.
        return rtc - kept.min()
    }
    private var lastVisibleSince: Long? = null

    /** The last event's type and the command types it answered, for the log when the service refuses it. */
    private var lastSent = "nothing"

    @Volatile private var connected = false
    private lateinit var commands: SkydiveCommands
    private lateinit var report: (SessionProgress) -> Unit

    fun sendFollowUp(text: String) {
        require(text.isNotBlank())
        synchronized(control) {
            if (isStopped) return
            revision++
            corrections.trySend(text)
        }
    }

    fun cancel() {
        synchronized(control) {
            isStopped = true
            execution?.cancel()
        }
    }

    suspend fun run(
        goal: String,
        onProgress: (SessionProgress) -> Unit,
    ): SessionResult =
        supervisorScope {
            val work =
                async(start = CoroutineStart.LAZY) {
                    report = onProgress
                    startNanos = nanoTime()
                    progress(SessionPhase.CONNECTING, tr("Connecting to the phone screen…", "연결하는 중…"))
                    commands = SkydiveCommands(session.connect(goal), supportsPinch = session.supportsPinch)
                    connected = true
                    progress(SessionPhase.LISTENING, idle)
                    coroutineScope {
                        val video =
                            launch {
                                session.stream()
                                throw SkydiveFailure("OpenPhoneUse stopped receiving screen frames.")
                            }
                        try {
                            var result: SessionResult? = null
                            while (result == null) {
                                result =
                                    select {
                                        corrections.onReceive { correction ->
                                            steer(correction)
                                            null
                                        }
                                        session.events.onReceive { receive(Json.parseToJsonElement(it).jsonObject) }
                                    }
                            }
                            result
                        } finally {
                            video.cancel()
                        }
                    }
                }
            synchronized(control) {
                check(execution == null)
                execution = work
                if (isStopped) work.cancel()
            }
            try {
                work.await()
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
                when {
                    !isStopped -> failure(tr("The Skydive connection timed out.", "Skydive 연결 시간이 초과됐어요."))
                    connected -> result(SessionOutcome.COMPLETED, tr("Done after $inputSummary.", "마쳤어요 · 폰 조작 ${effects}번"))
                    else -> result(SessionOutcome.CANCELLED, tr("Stopped OpenPhoneUse.", "연결하기 전에 중단했어요."))
                }
            } catch (_: SkydiveDisconnected) {
                disconnected()
            } catch (_: ClosedReceiveChannelException) {
                disconnected()
            } catch (error: SkydiveFailure) {
                failure(checkNotNull(error.message))
            } catch (_: Exception) {
                failure(tr("The Skydive screen connection failed. Check the network and screen control setup.", "Skydive에 연결하지 못했어요. 네트워크와 접근성 설정을 확인해 주세요."))
            } finally {
                corrections.close()
                withContext(NonCancellable) {
                    work.cancelAndJoin()
                    session.close()
                }
            }
        }

    private fun result(
        outcome: SessionOutcome,
        summary: String,
    ) = if (uncertain) {
        SessionResult(
            SessionOutcome.UNKNOWN,
            tr("OpenPhoneUse lost the result of a phone input. Check the screen before retrying.", "마지막 조작의 결과를 확인하지 못했어요. 다시 하기 전에 화면을 확인해 주세요."),
            effects,
            steps.toList(),
            latestReply,
            replies.toList(),
        )
    } else if (outcome == SessionOutcome.COMPLETED && effects == 0 && answers == 0 && serviceLabels == 0 && drawings == 0) {
        val detail =
            session.streamProblem?.let { "$it." } ?: if (skippedDrawings > 0) tr("No drawings could be shown.", "그림을 표시하지 못했어요.") else tr("No reply received.", "받은 답이 없어요.")
        SessionResult(outcome, "$summary $detail", effects, steps.toList(), latestReply, replies.toList())
    } else {
        SessionResult(outcome, summary, effects, steps.toList(), latestReply, replies.toList())
    }

    private fun failure(reason: String) =
        result(
            SessionOutcome.FAILED,
            if (effects > 0) tr("$reason Earlier inputs ($effects) may have changed the phone.", "$reason 앞서 한 조작 ${effects}번은 이미 반영됐을 수 있어요.") else reason,
        )

    private fun disconnected(event: JsonObject? = null): SessionResult {
        val reason = event?.code("reason")
        return when {
            event == null -> failure(tr("Skydive disconnected.", "Skydive 연결이 끊겼어요."))
            reason?.endsWith("_error") == true -> failure("Skydive closed the session ($reason).")
            else -> result(SessionOutcome.COMPLETED, "Skydive closed the session${reason?.let { " ($it)" }.orEmpty()} after $inputSummary.")
        }
    }

    private fun JsonObject.code(vararg keys: String): String? {
        val source = obj("error") ?: this
        return keys.firstNotNullOfOrNull { key -> source.str(key)?.takeIf { it != "error" && CODE.matches(it) } }
    }

    private fun progress(
        phase: SessionPhase,
        message: String,
    ) = report(SessionProgress(phase, message, latestReply, steps.toList(), effects, replies.toList()))

    private fun send(
        type: String,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): String {
        val eventId = "evt_" + UUID.randomUUID().toString().replace("-", "")
        val event =
            buildJsonObject {
                put("event_id", eventId)
                put("type", type)
                fields()
            }.toString()
        if (event.toByteArray().size > 65536) throw SkydiveFailure("The Skydive message exceeded its 64 KiB protocol limit.")
        if (!session.send(event)) throw SkydiveDisconnected()
        lastSent = type
        return eventId
    }

    private fun steer(text: String) {
        commands.discardDrag()
        pending +=
            send("input.text.append") {
                put("text", text)
                put("source", "typed")
                put("submission_id", UUID.randomUUID().toString())
            }
        sentRevision++
        labelIsLast = false
        progress(SessionPhase.THINKING, tr("Sending your message…", "지시를 보내는 중…"))
    }

    private suspend fun receive(event: JsonObject): SessionResult? {
        when (event.str("type")) {
            "input.accepted" -> {
                if (pending.remove(event.str("client_event_id")) && pending.isEmpty()) {
                    progress(SessionPhase.THINKING, tr("Message received", "지시를 받았어요"))
                }
            }

            "computer.safety.started" -> {
                checking = true
                progress(SessionPhase.THINKING, tr("Checking the action…", "동작을 확인하는 중…"))
            }

            "computer.safety.finished" -> {
                checking = false
                if (event.str("outcome") == "blocked") return blocked(event.str("explanation"))
            }

            "computer.commands" -> {
                return batch(event["updates"] as? JsonArray ?: return failure("Skydive sent an invalid command batch."))
            }

            "annotations.clear" -> {
                session.draw(commands.clearInk().ink)
            }

            "computer.label.updated" -> {
                val text = event.displayText() ?: event.obj("label")?.displayText()
                if (text != null) serviceLabels++
                if (session.overlayProblem == null) session.showLabel(text)
                // The same words again (a label repeated, or one already said by a mark) are not a new reply.
                if (answers == 0 && text != null && (labelIsLast || replies.lastOrNull()?.trim() != text.trim())) {
                    if (labelIsLast) replies[replies.lastIndex] = text else replies += text
                    session.showReply(text, update = labelIsLast)
                    labelIsLast = true
                }
                spoken(text)
            }

            "error" -> {
                val code = listOfNotNull(event.code("code", "type", "reason"), event.code("param")).joinToString(": ")
                // What the service refused, never its free text: it can quote what was typed.
                warn("session error ${code.ifEmpty { "without a code" }}; last sent $lastSent")
                val detail = if (code.isEmpty()) "" else " ($code)"
                return failure(tr("Skydive reported a session error$detail.", "Skydive 서버가 오류로 세션을 끝냈어요$detail."))
            }

            "session.closed" -> {
                return disconnected(event)
            }
        }
        return null
    }

    /**
     * OpenAI stopped one action. It stays undone and nothing is sent to get around it, but the session goes on, so the
     * user can read why and say what to do next. Only [BLOCKED_LIMIT] blocks with no input in between end it.
     */
    private suspend fun blocked(explanation: String?): SessionResult? {
        commands.discardDrag()
        commands.releaseModifiers()
        val why = explanation?.replace(Regex("\\s+"), " ")?.trim()?.take(SPOKEN_LIMIT)?.trimEnd('.')?.takeIf { it.isNotEmpty() }?.let { ": $it" }.orEmpty()
        steps += PhoneActionStep(steps.size + 1, "safety", "Blocked by OpenAI", "blocked")
        if (++blocks >= BLOCKED_LIMIT) {
            val reason = tr("OpenAI kept blocking the action$why.", "OpenAI가 동작을 계속 막아서 세션을 끝냈어요$why.")
            session.showStopReason(reason)
            return failure(reason)
        }
        val notice = tr("OpenAI blocked this action$why. Tell me what to do next.", "OpenAI가 이 동작을 막았어요$why. 다음에 할 일을 말씀해 주세요.")
        replies += notice
        labelIsLast = false
        session.showNotice(notice)
        progress(SessionPhase.LISTENING, notice)
        return null
    }

    private suspend fun batch(updates: JsonArray): SessionResult? {
        val results = mutableListOf<JsonObject>()
        var terminal: SessionResult? = null
        val precedingBatch = lastInputMonoMillis
        val previousEffects = effects
        val fresh = session.frameAfterInput
        var broken = false
        for (update in updates) {
            currentCoroutineContext().ensureActive()
            val item = update.jsonObject
            if (item.str("op") != "ready") continue
            val id = item.str("command_id")?.takeIf(String::isNotBlank) ?: return failure("Skydive sent a command without an ID.")
            val previous = acknowledged[id]
            if (previous != null) {
                results += previous
                if (previous.str("status") != "succeeded") broken = true
                continue
            }
            val command = item.obj("command") ?: return failure("Skydive sent a command without a body.")
            val capture = (item["input_video_capture_ntp_ms"] as? JsonPrimitive)?.longOrNull ?: 0
            val visibleSince = session.visibleSinceMillis
            if (lastVisibleSince != visibleSince) {
                commands.discardDrag()
                lastVisibleSince = visibleSince
            }
            // The wall-clock moment the app left the front, moved onto the monotonic clock.
            val stale = visibleSince == null || (
                capture > 0 &&
                    captureMono(capture) < maxOf(precedingBatch, visibleSince - (currentTimeMillis() - monoMillis()))
                )
            var succeeded = false
            val type = command.str("type").orEmpty()
            val needsFrame = type in POINTER_COMMANDS || commands.isLocalGesture(command)
            val ready = !needsFrame || (fresh && previousEffects == effects)
            val drawing = type.isSkydiveDrawing()
            val current =
                if (drawing) {
                    visibleSince != null || command.displayText() != null || session.overlayProblem == null
                } else {
                    !broken && ready && !stale
                }
            if (!drawing && stale && visibleSince != null) warn("not running $type: Skydive looked at a frame from before the last input or before the app was hidden")
            if (current && !checking && pending.isEmpty() && sentRevision == revision) {
                try {
                    session.currentDisplay?.let { now ->
                        // The phone turned since: a drag begun on the old layout means nothing now.
                        if (now != commands.display) commands.discardDrag()
                        commands.display = now
                    }
                    val action = commands.parse(command)
                    succeeded = true
                    when (action) {
                        is ScreenCommand.Draw -> {
                            deliver(action.ink)
                        }

                        is ScreenCommand.Input -> {
                            session.moveCursor(commands.x, commands.y)
                            // Outside the non-cancellable dispatch, so Stop works while it waits.
                            session.prepare(action.command)
                            repeat(action.count) {
                                if (succeeded) succeeded = perform(action, type)
                            }
                        }

                        is ScreenCommand.Wait -> {
                            val correction = withTimeoutOrNull(action.millis) { corrections.receive() }
                            if (correction != null) {
                                steer(correction)
                                succeeded = false
                            }
                        }

                        ScreenCommand.Move -> {
                            session.moveCursor(commands.x, commands.y)
                        }

                        is ScreenCommand.Confirm -> {
                            progress(SessionPhase.ACTING, action.title)
                            succeeded = session.confirm(action.title, action.detail)
                            progress(SessionPhase.LISTENING, idle)
                        }

                        // Only the status goes back: the service ends the session (invalid_event) on a text output.
                        ScreenCommand.Inspect -> Unit

                        ScreenCommand.Finished -> {
                            commands.releaseModifiers()
                            commands.discardDrag()
                        }

                        ScreenCommand.Hangup -> {
                            terminal = result(SessionOutcome.COMPLETED, tr("Skydive stopped after $inputSummary.", "Skydive가 멈췄어요 · 폰 조작 ${effects}번"))
                        }
                    }
                } catch (error: SkydiveFailure) {
                    succeeded = false
                    terminal = failure(checkNotNull(error.message))
                } catch (error: IllegalArgumentException) {
                    succeeded = false
                    commands.discardDrag()
                    val kind = type.removePrefix("computer.").takeIf(CODE::matches) ?: "unrecognized"
                    val skipped = "Skipped $kind" + (error as? SkydiveRejected)?.let { ": ${it.reason}" }.orEmpty()
                    if (drawing) skippedDrawings++
                    steps += PhoneActionStep(steps.size + 1, kind, skipped, "unsupported")
                    if (++unsupported >= UNSUPPORTED_LIMIT) {
                        terminal = failure("Skydive sent $UNSUPPORTED_LIMIT inputs in a row that this phone cannot perform.")
                    } else if (!drawing || command.displayText() == null) {
                        progress(SessionPhase.LISTENING, skipped)
                    }
                }
                if (succeeded) unsupported = 0
            } else {
                commands.discardDrag()
                if (drawing) skippedDrawings++
            }
            if (!succeeded) broken = true
            val receipt =
                buildJsonObject {
                    put("command_id", id)
                    put("status", if (succeeded) "succeeded" else "failed")
                    put("timestamp", (nanoTime() - startNanos) / 1000)
                    if (!succeeded) put("code", "execution_failed")
                }
            acknowledged[id] = receipt
            results += receipt
            if (terminal != null) break
        }
        if (results.isNotEmpty()) {
            send("computer.command.results") {
                put("results", JsonArray(results))
                put("held_modifiers", JsonArray(commands.heldModifiers.map(::JsonPrimitive)))
            }
            lastSent += updates.mapNotNull { (it as? JsonObject)?.obj("command")?.str("type")?.takeIf(CODE::matches) }
        }
        return terminal
    }

    private suspend fun deliver(ink: SkydiveInk) {
        val mark = ink as? SkydiveInk.Mark
        mark?.label?.takeIf { replies.lastOrNull()?.trim() != it.trim() }?.let {
            answers++
            replies += it
            labelIsLast = false
            session.showReply(it)
            spoken(it)
        }
        if (mark != null) {
            session.overlayProblem?.let {
                if (mark.label != null) return
                throw SkydiveRejected(it)
            }
        }
        session.draw(ink)?.let { throw SkydiveRejected(it) }
        if (mark != null) drawings++
    }

    private suspend fun perform(
        action: ScreenCommand.Input,
        type: String,
    ): Boolean {
        currentCoroutineContext().ensureActive()
        val rev = sentRevision
        progress(SessionPhase.ACTING, action.detail)
        val before = nanoTime()
        var status = "outcome_unknown"
        try {
            withContext(NonCancellable) {
                if (isStopped || rev != revision || session.visibleSinceMillis == null) {
                    status = "not_dispatched"
                    return@withContext
                }
                action.visual?.let { session.showInput(it) }
                uncertain = true
                session.perform(action.command)
                uncertain = false
                lastInputMonoMillis = monoMillis()
                effects++
                blocks = 0
                status = "ok"
            }
            return status == "ok"
        } catch (error: SkydiveFailure) {
            uncertain = false
            status = "not_dispatched"
            throw error
        } catch (error: SkydiveRejected) {
            uncertain = false
            status = "not_dispatched"
            throw error
        } finally {
            steps +=
                PhoneActionStep(
                    number = steps.size + 1,
                    kind = action.kind ?: type.removePrefix("computer."),
                    detail = action.detail,
                    status = status,
                    durationMs = (nanoTime() - before) / 1_000_000,
                    backend = session.backend,
                )
            progress(SessionPhase.LISTENING, idle)
        }
    }

    private fun spoken(text: String?) {
        val line = text?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() } ?: return
        progress(SessionPhase.LISTENING, if (line.length > SPOKEN_LIMIT) line.take(SPOKEN_LIMIT - 1) + "…" else line)
    }

    private companion object {
        const val NTP_EPOCH_MILLIS = 2_208_988_800_000L
        const val OFFSET_MATCH_MS = 3L
        const val UNSUPPORTED_LIMIT = 20
        const val BLOCKED_LIMIT = 3
        const val SPOKEN_LIMIT = 160
        val POINTER_COMMANDS = setOf("computer.click", "computer.scroll", "computer.drag", "computer.release")
        val CODE = Regex("[A-Za-z0-9_.:-]{1,64}")
    }
}
