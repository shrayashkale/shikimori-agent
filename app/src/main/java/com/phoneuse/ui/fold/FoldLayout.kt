package com.phoneuse.ui.fold

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.phoneuse.chat.ChatMessage
import com.phoneuse.chat.MessageRole

enum class FoldMode {
    /** Folded (or any narrow window): the phone layout, list in the drawer. */
    PHONE,

    /** Unfolded, tablets and tabletop: the single chat, centered, with the tab bar. */
    TWO_PANE,

    /** A small window beside the app being operated: progress only (board UnfoldedSplit). */
    SPLIT_PROGRESS,
}

/** Window size and chat state → layout. Pure, so the rules are unit-tested. */
object FoldLayoutPolicy {
    /** From this width the chat is centered in a wider window (unfolded Fold, tablets). */
    const val WIDE_DP = 600

    /** [runningHere]: the agent is working on the conversation on screen. */
    fun decide(widthDp: Int, multiWindow: Boolean, runningHere: Boolean): FoldMode = when {
        multiWindow && runningHere && widthDp < WIDE_DP -> FoldMode.SPLIT_PROGRESS
        widthDp >= WIDE_DP -> FoldMode.TWO_PANE
        else -> FoldMode.PHONE
    }

    /** The progress layout shows only the request being worked on and what followed it. */
    fun latestExchange(messages: List<ChatMessage>): List<ChatMessage> {
        val start = messages.indexOfLast { it.role == MessageRole.USER }
        return if (start <= 0) messages else messages.subList(start, messages.size)
    }
}

/** Whether the app shares the screen with another app (split screen, pop-up view); re-read on every configuration change. */
@Composable
fun rememberMultiWindow(): Boolean {
    val activity = LocalActivity.current ?: return false
    val config = LocalConfiguration.current
    return remember(activity, config) { activity.isInMultiWindowMode }
}
