package com.phoneuse.ui.fold

import com.phoneuse.chat.ChatMessage
import com.phoneuse.chat.MessageRole
import org.junit.Assert.assertEquals
import org.junit.Test

class FoldLayoutPolicyTest {
    private fun decide(width: Int, multiWindow: Boolean = false, runningHere: Boolean = false) =
        FoldLayoutPolicy.decide(width, multiWindow, runningHere)

    // --- width ---

    @Test fun narrowWindowsUseThePhoneLayout() {
        assertEquals(FoldMode.PHONE, decide(360))
        assertEquals(FoldMode.PHONE, decide(599))
    }

    @Test fun wideWindowsCenterTheSingleChat() {
        assertEquals(FoldMode.TWO_PANE, decide(600))
        assertEquals(FoldMode.TWO_PANE, decide(832))
        assertEquals(FoldMode.TWO_PANE, decide(1280, runningHere = true))
    }

    // --- side by side with another app ---

    @Test fun smallWindowBesideAnotherAppWhileWorkingShowsProgress() {
        assertEquals(FoldMode.SPLIT_PROGRESS, decide(360, multiWindow = true, runningHere = true))
    }

    @Test fun smallWindowBesideAnotherAppWhenIdleIsThePhoneLayout() {
        assertEquals(FoldMode.PHONE, decide(360, multiWindow = true))
    }

    @Test fun wideWindowInMultiWindowUsesTheWidthLayout() {
        assertEquals(FoldMode.TWO_PANE, decide(700, multiWindow = true, runningHere = true))
    }

    @Test fun fullScreenPhoneWhileWorkingIsThePhoneLayout() {
        assertEquals(FoldMode.PHONE, decide(360, runningHere = true))
    }

    // --- progress layout content ---

    private fun msg(id: Long, role: MessageRole) = ChatMessage(id, 1, role, "t$id", emptyList(), id)

    @Test fun latestExchangeStartsAtTheLastUserMessage() {
        val messages = listOf(msg(1, MessageRole.USER), msg(2, MessageRole.ASSISTANT), msg(3, MessageRole.USER), msg(4, MessageRole.ASSISTANT))
        assertEquals(listOf(3L, 4L), FoldLayoutPolicy.latestExchange(messages).map { it.id })
        assertEquals(emptyList<ChatMessage>(), FoldLayoutPolicy.latestExchange(emptyList()))
        // No user message at all: everything.
        assertEquals(listOf(2L), FoldLayoutPolicy.latestExchange(listOf(msg(2, MessageRole.ASSISTANT))).map { it.id })
    }
}
