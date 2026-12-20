package com.phoneuse.skydive

import com.phoneuse.app.ChatCard
import com.phoneuse.chat.Attachment
import com.phoneuse.chat.ChatMessage
import com.phoneuse.chat.InMemoryChatRepository
import com.phoneuse.chat.MessageRole
import com.phoneuse.chat.StepLog
import com.phoneuse.ui.chat.ChatRunner
import com.phoneuse.ui.chat.ChatViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSession : LiveSession {
    override val progress = MutableStateFlow<SessionProgress?>(null)
    val goals = mutableListOf<String>()
    val instructions = mutableListOf<String>()
    var blocked: String? = null
    private var end = CompletableDeferred<SessionResult>()
    private val replies = mutableListOf<String>()
    private val steps = mutableListOf<PhoneActionStep>()

    override fun blocker() = blocked

    override suspend fun run(goal: String): SessionResult {
        goals += goal
        end = CompletableDeferred()
        replies.clear()
        steps.clear()
        return end.await().also { progress.value = null }
    }

    override fun followUp(text: String) {
        instructions += text
    }

    override fun stop() = finish("Stopped")

    fun does(step: String) {
        steps += PhoneActionStep(steps.size + 1, "click", step, "ok")
        report()
    }

    fun cannot(step: String) {
        steps += PhoneActionStep(steps.size + 1, "mark", step, "unsupported")
        report()
    }

    fun says(reply: String) {
        replies += reply
        report()
    }

    private fun report() {
        progress.value = SessionProgress(SessionPhase.LISTENING, "", replies.lastOrNull(), steps.toList(), steps.size, replies.toList())
    }

    fun finish(summary: String) {
        end.complete(SessionResult(SessionOutcome.COMPLETED, summary, steps.size, steps.toList(), replies.lastOrNull(), replies.toList()))
    }
}

private class IdleAgent : ChatRunner {
    override val running = MutableStateFlow(false)
    override val activeConversation = MutableStateFlow<Long?>(null)
    override val streamingText = MutableStateFlow("")
    override val liveSteps = MutableStateFlow<List<StepLog>>(emptyList())
    override val card = MutableStateFlow<ChatCard?>(null)
    val sent = mutableListOf<String>()
    override fun send(conversationId: Long?, text: String, fromCard: Boolean, attachments: List<Attachment>): Boolean = sent.add(text)
    override fun steer(text: String) = false
    override fun stop() = Unit
    override fun answer(cardId: Long, text: String) = false
}

@OptIn(ExperimentalCoroutinesApi::class)
class SkydiveChatTest {
    private class Setup(scope: TestScope) {
        val repo = InMemoryChatRepository()
        val session = FakeSession()
        val agent = IdleAgent()
        val chat = SkydiveChat(repo, session, scope.backgroundScope)
        val vm = ChatViewModel(repo, SkydiveChatRunner(agent, chat, scope.backgroundScope), scope.backgroundScope)

        /** What the bubble does, with the app then opened on that conversation. */
        fun start(text: String, conversation: Long? = vm.current.value): Boolean =
            chat.start(conversation, text).also { started -> if (started) vm.select(chat.activeConversation.value!!) }
        suspend fun stored(): List<ChatMessage> = repo.messages(vm.current.value!!).first()
    }

    @Test
    fun aSessionIsOneExchangeOfTheConversation() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        assertTrue(s.start("날씨 열어줘"))
        advanceUntilIdle()
        assertEquals(listOf("날씨 열어줘"), s.session.goals)
        assertTrue(s.agent.sent.isEmpty())
        assertTrue(s.vm.runningHere.value)
        assertTrue(s.vm.live.value)

        s.session.does("tap (1, 2)")
        s.session.says("맑아요")
        advanceUntilIdle()
        assertEquals("맑아요", s.vm.streamingText.value)
        assertEquals(listOf("tap (1, 2)"), s.vm.liveSteps.value.map { it.text })

        val id = s.vm.current.value!!
        s.session.finish("끝")
        advanceUntilIdle()
        assertFalse(s.vm.running.value)
        assertFalse(s.vm.live.value)
        assertEquals(id, s.vm.current.value)
        val reply = s.stored().last()
        assertEquals(listOf("날씨 열어줘", "맑아요"), s.stored().map { it.text })
        assertEquals(listOf("tap (1, 2)"), reply.steps.map { it.text })
        assertNull("a finished session leaves no note", reply.extras.notice)
        // The reply repeats what was on screen: later runs must not take it for the user's words.
        assertTrue(s.repo.thirdPartySeen(id))
    }

    @Test
    fun anInstructionSplitsTheReplies() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        s.start("첫 번째")
        s.session.does("a")
        s.session.says("하나")
        assertTrue(s.vm.send("두 번째"))
        advanceUntilIdle()
        assertEquals(listOf("두 번째"), s.session.instructions)
        assertEquals("", s.vm.streamingText.value)
        assertTrue(s.vm.live.value)
        s.session.does("b")
        s.session.says("둘")
        s.session.finish("끝")
        advanceUntilIdle()
        assertEquals(listOf("첫 번째", "하나", "두 번째", "둘"), s.stored().map { it.text })
        assertEquals(listOf(listOf("a"), listOf("b")), s.stored().filter { it.role == MessageRole.ASSISTANT }.map { m -> m.steps.map { it.text } })
    }

    /** An unsupported input is left out of the stored steps, but still counted, so it never shifts later ones. */
    @Test
    fun unsupportedStepsBeforeAnInstructionDoNotRepeatAfterIt() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        s.start("첫 번째")
        s.session.cannot("mark")
        s.session.does("a")
        s.session.says("하나")
        assertTrue(s.vm.send("두 번째"))
        advanceUntilIdle()
        assertTrue(s.vm.liveSteps.value.isEmpty())
        s.session.does("b")
        advanceUntilIdle()
        assertEquals(listOf("b"), s.vm.liveSteps.value.map { it.text })
        s.session.finish("끝")
        advanceUntilIdle()
        assertEquals(listOf(listOf("a"), listOf("b")), s.stored().filter { it.role == MessageRole.ASSISTANT }.map { m -> m.steps.map { it.text } })
    }

    @Test
    fun aSpokenSessionStartsWithoutText() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        assertFalse(s.vm.send(" "))
        assertTrue(s.start(""))
        advanceUntilIdle()
        assertEquals(listOf(""), s.session.goals)
        assertTrue(s.stored().single().text.isNotBlank())
        // Shown as the "Skydive 시작" event line, not as words the user wrote.
        assertTrue(SkydiveStart.isStart(s.stored().single().text))
        assertFalse("one session at a time", s.start("또"))
    }

    @Test
    fun severalRepliesAreKeptOneByOneForTheChat() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        s.start("알람 맞춰줘")
        s.session.says("시계 앱을 열게요")
        s.session.says("7시로 맞췄어요")
        s.session.finish("끝")
        advanceUntilIdle()
        val reply = s.stored().last()
        // Later runs read the joined text; the chat folds all but the last.
        assertEquals("시계 앱을 열게요\n\n7시로 맞췄어요", reply.text)
        assertEquals(listOf("시계 앱을 열게요", "7시로 맞췄어요"), reply.extras.spoken)
    }

    @Test
    fun aSingleReplyNeedsNoSpokenList() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        s.start("하나")
        s.session.says("답")
        s.session.finish("끝")
        advanceUntilIdle()
        assertTrue(s.stored().last().extras.spoken.isEmpty())
    }

    @Test
    fun startLinesOfEveryVersionAreRecognised() {
        for (text in listOf("Skydive 시작", "Skydive started", "말로 지시할게요", "I'll say what to do", SkydiveStart.text())) {
            assertTrue(text, SkydiveStart.isStart(text))
        }
        assertFalse(SkydiveStart.isStart("Skydive 시작해서 날씨 봐줘"))
    }

    @Test
    fun stoppingStoresHowItEndedAndTheNextSessionStartsClean() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        s.start("하나")
        s.session.says("답")
        s.vm.stop()
        advanceUntilIdle()
        val id = s.vm.current.value
        assertTrue(s.start("둘"))
        s.session.finish("답 없음")
        advanceUntilIdle()
        assertEquals(id, s.vm.current.value)
        assertEquals(listOf("하나", "답", "둘", "다 했어요."), s.stored().map { it.text })
    }

    @Test
    fun aBlockedSessionStoresNothing() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        s.session.blocked = "sign in"
        assertFalse(s.start("해줘"))
        advanceUntilIdle()
        assertNull(s.vm.current.value)
        assertTrue(s.repo.conversations().first().isEmpty())
    }

    @Test
    fun theChatStillGoesToTheAgentAndNeverBesideASession() = runTest(UnconfinedTestDispatcher()) {
        val s = Setup(this)
        assertTrue(s.vm.send("보통"))
        assertEquals(listOf("보통"), s.agent.sent)
        assertTrue(s.session.goals.isEmpty())
        s.vm.newChat()
        s.start("실시간")
        advanceUntilIdle()
        assertFalse(s.vm.sendCardPrompt("카드"))
        assertEquals(listOf("보통"), s.agent.sent)
        s.vm.newChat()
        assertFalse("another chat cannot steer it", s.vm.send("다른 대화"))
    }
}
