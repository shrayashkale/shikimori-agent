package com.phoneuse.assist

import com.phoneuse.i18n.tr
import com.phoneuse.app.AssistAction
import com.phoneuse.chat.Conversation
import com.phoneuse.ui.chat.TopicChoice
import com.phoneuse.ui.chat.UserTopics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Where a sheet message goes: the same hidden topic the app's composer would continue ([TopicChoice] with the user's
 * own last topic first; routines' topics and those of runs the user did not send never), or a new one (null).
 * Topics are never shown, so the sheet has no choice of its own to offer.
 */
fun assistTarget(conversations: List<Conversation>, now: Long, topics: UserTopics, routineTopics: Set<Long>): Long? =
    TopicChoice.target(null, conversations, now, topics.last, routineTopics + topics.others())

/** Why an ASSIST run cannot start now, or null when it can: the overlay needs the accessibility service, and one run at a time. */
fun assistBlocker(serviceReady: Boolean, running: Boolean): String? = when {
    !serviceReady -> AssistSender.NO_SERVICE
    running -> AssistSender.BUSY
    else -> null
}

/**
 * Whether the sheet may open the microphone by itself as it opens. Only a saved "Talk right away" does, and only when
 * the system opened the sheet, the microphone is already allowed, recognition runs inside the sheet and a task can
 * start. A locked phone waits for a tap, because dictated words go straight to the agent. So does a phone whose
 * screen has turned off, and a phone with TalkBack on, whose own announcement the microphone would pick up.
 */
fun shouldListenOnOpen(
    action: AssistAction?,
    openedBySystem: Boolean,
    micGranted: Boolean,
    inSheetRecognizer: Boolean,
    canStartTask: Boolean,
    keyguardLocked: Boolean,
    screenOn: Boolean,
    touchExploration: Boolean,
): Boolean = action == AssistAction.TYPE && openedBySystem && micGranted && inSheetRecognizer && canStartTask &&
    !keyguardLocked && screenOn && !touchExploration

/** What [AssistSender.submit] did with a message. */
sealed interface SubmitResult {
    /** Blank text: nothing happened. */
    data object Empty : SubmitResult

    /** The run cannot start; the sheet stays open with the text and shows [reason]. */
    data class Blocked(val reason: String) : SubmitResult

    /** The sheet was hidden and the message is on its way. */
    data object Sent : SubmitResult
}

/**
 * Sends a sheet message: checks [blocker] first (a reason the run cannot start, or null), then hides the sheet,
 * waits [settleMs] for the screen to return to the app underneath, and hands the text to [send]
 * (AgentRunner.send with Source.ASSIST). [scope] must outlive the session.
 */
class AssistSender(
    private val scope: CoroutineScope,
    private val send: (conversationId: Long?, text: String) -> Boolean,
    private val blocker: () -> String? = { null },
    private val settleMs: Long = SETTLE_MS,
    private val wait: suspend (Long) -> Unit = { delay(it) },
    /** A tapped "이 화면으로 할 일" row: its text came from the model, never as the user's authorization to send. */
    private val sendSuggested: (conversationId: Long?, text: String) -> Boolean = send,
) {
    /** [suggested]: [text] is a suggestion the user tapped, not words they wrote (see [sendSuggested]). */
    fun submit(text: String, conversationId: Long?, suggested: Boolean = false, hide: () -> Unit): SubmitResult {
        val message = text.trim()
        if (message.isEmpty()) return SubmitResult.Empty
        blocker()?.let { return SubmitResult.Blocked(it) }
        hide()
        scope.launch {
            wait(settleMs)
            // A false result (the state changed during the wait) is already reported by the runner's toast.
            if (suggested) sendSuggested(conversationId, message) else send(conversationId, message)
        }
        return SubmitResult.Sent
    }

    companion object {
        const val SETTLE_MS = 300L
        val NO_SERVICE: String get() = tr("Please turn on the accessibility service", "접근성 서비스를 켜주세요")
        val BUSY: String get() = tr("Already running. Send again when it's done", "이미 실행 중이에요. 끝난 뒤 다시 보내 주세요")
    }
}
