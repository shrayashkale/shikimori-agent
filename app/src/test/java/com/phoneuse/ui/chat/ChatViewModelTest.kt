package com.phoneuse.ui.chat

import com.phoneuse.app.ChatCard
import com.phoneuse.chat.Attachment
import com.phoneuse.chat.ChatRepository
import com.phoneuse.chat.InMemoryChatRepository
import com.phoneuse.chat.MessageRole
import com.phoneuse.chat.StepLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mimics AgentRunner: creates the conversation when given none, stores the user message, then (on [finish]) the reply. */
private class FakeRunner(private val repo: ChatRepository, private val scope: CoroutineScope) : ChatRunner {
    override val running = MutableStateFlow(false)
    override val activeConversation = MutableStateFlow<Long?>(null)
    override val streamingText = MutableStateFlow("")
    override val liveSteps: StateFlow<List<StepLog>> = MutableStateFlow(emptyList())
    override val card = MutableStateFlow<ChatCard?>(null)

    val sent = mutableListOf<Pair<Long?, String>>()
    val fromCard = mutableListOf<Boolean>()
    val attached = mutableListOf<List<Attachment>>()
    val steered = mutableListOf<String>()
    val answers = mutableListOf<Pair<Long, String>>()
    var stops = 0

    var refuse = false

    /** False: the run stays before conversation creation (e.g. it fails early, or is still starting). */
    var createsConversation = true

    fun endWithoutReply() {
        running.value = false
    }

    override fun send(conversationId: Long?, text: String, fromCard: Boolean, attachments: List<Attachment>): Boolean {
        if (running.value || refuse) return false
        running.value = true
        sent += conversationId to text
        this.fromCard += fromCard
        attached += attachments
        if (!createsConversation) return true
        scope.launch {
            val id = conversationId ?: repo.createConversation(text.take(30))
            activeConversation.value = id
            repo.addMessage(id, MessageRole.USER, text)
        }
        return true
    }

    fun finish(reply: String) {
        scope.launch {
            repo.addMessage(activeConversation.value!!, MessageRole.ASSISTANT, reply)
            running.value = false
        }
    }

    override fun steer(text: String): Boolean = !refuse && steered.add(text)

    override fun stop() {
        stops++
    }

    override fun answer(cardId: Long, text: String): Boolean = !refuse && answers.add(cardId to text)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    private fun TestScope.setup(): Triple<InMemoryChatRepository, FakeRunner, ChatViewModel> {
        val repo = InMemoryChatRepository()
        val runner = FakeRunner(repo, backgroundScope)
        val vm = ChatViewModel(repo, runner, backgroundScope)
        return Triple(repo, runner, vm)
    }

    @Test fun oneTimelineKeepsTaskHistoryAndCardOwnershipSeparate() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        vm.send("first")
        advanceUntilIdle()
        val first = vm.current.value!!
        runner.finish("one")
        advanceUntilIdle()
        vm.newChat()
        assertEquals(2, vm.timeline.value.messages.size)
        vm.send("second")
        advanceUntilIdle()
        val second = vm.current.value!!
        assertFalse(vm.continueTopic(first))
        runner.finish("two")
        advanceUntilIdle()
        // A card of the earlier topic still works: its prompt goes to that topic, where the card's context is.
        assertTrue(vm.sendCardPrompt("old card", first))
        assertEquals(first to "old card", runner.sent.last())
        assertEquals(first, vm.current.value)
        assertEquals(ChatView.TIMELINE, vm.view.value)
        runner.finish("ok")
        advanceUntilIdle()
        assertTrue(vm.continueTopic(first))
        assertEquals(listOf("first","one","old card","ok"), vm.messages.value.map { it.text })
        vm.send("again")
        advanceUntilIdle()
        assertEquals(first, runner.sent.last().first)
        assertEquals(listOf("first","one","second","two","old card","ok","again"), vm.timeline.value.messages.map { it.text })
        runner.finish("three")
        advanceUntilIdle()
        repo.delete(first)
        assertNull(vm.current.value)
        assertFalse(vm.continueTopic(first))
        assertEquals(listOf("second","two"), vm.timeline.value.messages.map { it.text })
    }

    @Test fun todayAndTopicDetailsDoNotChangeTheFeedOrLeakToANewTopic() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val id = repo.createConversation("old")
        repo.addMessage(id, MessageRole.ASSISTANT, "secret", thirdParty = true)
        vm.showToday()
        assertEquals(ChatView.TODAY, vm.view.value)
        vm.select(id)
        assertEquals("a topic opens in the one timeline", ChatView.TIMELINE, vm.view.value)
        vm.select(id, detail = true)
        assertEquals(ChatView.TOPIC, vm.view.value)
        vm.showTimeline()
        assertEquals(id, vm.current.value)
        assertTrue(vm.send("continue"))
        advanceUntilIdle()
        assertEquals(id, runner.sent.last().first)
        runner.finish("ok")
        advanceUntilIdle()
        vm.newChat()
        assertEquals(ChatView.TIMELINE, vm.view.value)
        vm.send("new")
        advanceUntilIdle()
        assertEquals(null, runner.sent.last().first)
        assertEquals(4, vm.timeline.value.messages.size)
        assertFalse(repo.thirdPartySeen(vm.current.value!!))
        assertEquals(listOf("new"), vm.messages.value.map { it.text })
    }

    @Test fun olderPagesSurviveSameTimeInsertsAndRemoveDeletedTopics() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository { 10L }
        val a = repo.createConversation("a")
        val b = repo.createConversation("b")
        repeat(100) { repo.addMessage(if (it % 2 == 0) a else b, MessageRole.USER, "$it") }
        val vm = ChatViewModel(repo, FakeRunner(repo, this), backgroundScope)
        assertEquals(40, vm.timeline.value.messages.size)
        vm.loadOlder()
        repo.addMessage(b, MessageRole.USER, "100")
        assertEquals((20..100).map { "$it" }, vm.timeline.value.messages.map { it.text })
        vm.loadOlder()
        assertFalse(vm.timeline.value.hasOlder)
        assertEquals((0..100).map { "$it" }, vm.timeline.value.messages.map { it.text })
        repo.delete(a)
        assertEquals((1..99 step 2).map { "$it" } + "100", vm.timeline.value.messages.map { it.text })
    }

    @Test
    fun sendWithoutConversationCreatesOne() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        assertNull(vm.current.value)

        vm.send("  다크 모드 켜줘 ")
        advanceUntilIdle()

        assertEquals(listOf<Pair<Long?, String>>(null to "다크 모드 켜줘"), runner.sent)
        val id = vm.current.value
        assertEquals(runner.activeConversation.value, id)
        assertEquals(listOf("다크 모드 켜줘"), vm.messages.value.map { it.text })
        assertEquals(listOf(id), vm.conversations.value.map { it.id })
        assertTrue(vm.live.value)

        runner.finish("켰어요")
        advanceUntilIdle()
        assertEquals(id, vm.current.value)
        assertEquals(listOf("다크 모드 켜줘", "켰어요"), vm.messages.value.map { it.text })
        assertFalse(vm.live.value)
    }

    @Test
    fun routinesSentenceStartsItsOwnRunAndNeverAnswersOrSteers() = runTest(UnconfinedTestDispatcher()) {
        // The routines screen's sentence is the user's own words, in a new conversation, without the composer's
        // attachments; while a run or a question card is open it is refused (the screen keeps the sentence).
        val (repo, runner, vm) = setup()
        val old = repo.createConversation("t")
        vm.select(old)
        val photo = Attachment.image("a.jpg")
        vm.attach(listOf(photo))
        assertTrue(vm.startTyped("루틴 만들어줘: 매일 8시에 날씨"))
        assertEquals(listOf<Pair<Long?, String>>(null to "루틴 만들어줘: 매일 8시에 날씨"), runner.sent)
        assertEquals(listOf(false), runner.fromCard)
        assertEquals(listOf(emptyList<Attachment>()), runner.attached)
        assertEquals("the composer keeps its photo", listOf(photo), vm.pending.value)
        vm.select(old)
        assertEquals(listOf(photo), vm.pending.value)
        // A run is going: refused, not steered.
        assertFalse(vm.startTyped("또"))
        assertTrue(runner.steered.isEmpty())
        runner.finish("네")
        advanceUntilIdle()
        // A question card is open: refused, never taken as its answer.
        runner.card.value = ChatCard.Ask("어느 쪽?", listOf("A", "B"), 9)
        assertFalse(vm.startTyped("A"))
        assertTrue(runner.answers.isEmpty())
    }

    @Test
    fun cardPromptIsMarkedAndNeverSteers() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val id = repo.createConversation("t")
        vm.select(id)
        assertTrue(vm.sendCardPrompt("이 일정 그대로 저장해줘"))
        assertEquals(listOf<Pair<Long?, String>>(id to "이 일정 그대로 저장해줘"), runner.sent)
        assertEquals(listOf(true), runner.fromCard)
        // While a run is going, a card prompt is refused instead of becoming a steering instruction.
        assertFalse(vm.sendCardPrompt("또"))
        assertTrue(runner.steered.isEmpty())
        // Typed text stays unmarked.
        runner.finish("네")
        advanceUntilIdle()
        vm.send("고마워")
        assertEquals(listOf(true, false), runner.fromCard)
    }

    @Test
    fun attachmentsGoWithTheNextMessageAndCannotSteer() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        val photos = (1..5).map { Attachment.image("/a/$it.jpg") }
        // Only four fit; the rest come back so their files can be deleted.
        assertEquals(photos.drop(4), vm.attach(photos))
        assertEquals(photos.take(4), vm.pending.value)
        vm.detach(photos[3])
        assertEquals(photos.take(3), vm.pending.value)

        // A photo alone (no text) can be sent.
        assertTrue(vm.send("  "))
        assertEquals(listOf(photos.take(3)), runner.attached)
        assertTrue(vm.pending.value.isEmpty())

        // While the run goes, text with a photo is not taken as a steering instruction.
        vm.attach(listOf(photos[4]))
        assertFalse(vm.send("이것도"))
        assertTrue(runner.steered.isEmpty())
        assertEquals(listOf(photos[4]), vm.pending.value)
        assertFalse(vm.send(""))
    }

    /** One conversation, one composer: an import lands in the same draft whatever topic is underneath. */
    @Test
    fun inFlightImportLandsInTheOneDraftWhenTheTopicChanges() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val source = repo.createConversation("Source")
        val other = repo.createConversation("Other")
        vm.select(source)
        val draft = vm.attachmentDraft()
        val imported = CompletableDeferred<List<Attachment>>()
        val import = launch { assertTrue(vm.attachTo(draft, imported.await()).isEmpty()) }

        vm.select(other)
        val existing = Attachment.image("other.jpg")
        vm.attach(listOf(existing))
        val file = Attachment.image("pdf-page.jpg")
        imported.complete(listOf(file))
        import.join()

        assertEquals(listOf(existing, file), vm.pending.value)
        vm.select(source)
        assertEquals(listOf(existing, file), vm.pending.value)
    }

    @Test
    fun deletingTheShownTopicKeepsTheComposersAttachments() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val source = repo.createConversation("Source")
        vm.select(source)
        val draft = vm.attachmentDraft()

        vm.delete(source)
        val files = listOf(Attachment.image("pdf-page.jpg"))

        assertTrue(vm.attachTo(draft, files).isEmpty())
        assertEquals(files, vm.pending.value)
    }

    @Test
    fun followUpsAndLateFileImportsStayInTheOneComposer() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository()
        val runner = FakeRunner(repo, backgroundScope).apply { createsConversation = false }
        val moves = mutableListOf<Pair<Long?, Long>>()
        val vm = ChatViewModel(repo, runner, backgroundScope, onDraftMoved = { from, to -> moves += from to to })
        val draft = vm.attachmentDraft()
        val first = Attachment.image("first.jpg")
        val followUp = Attachment.image("follow-up.jpg")
        vm.attach(listOf(first))
        assertTrue(vm.send("Start"))
        assertTrue(vm.moveDraftOnFollow)
        val id = repo.createConversation("Start")
        runner.activeConversation.value = id
        assertEquals(listOf<Pair<Long?, Long>>(null to id), moves)
        val other = repo.createConversation("Other")
        vm.select(other)
        assertTrue(vm.attachTo(draft, listOf(followUp)).isEmpty())
        assertEquals(listOf(followUp), vm.pending.value)
        vm.select(id)
        assertEquals(listOf(followUp), vm.pending.value)
        runner.finish("Done")
        assertTrue(vm.send("Next"))
        assertEquals(id, runner.sent.last().first)
        assertEquals(listOf(listOf(first), listOf(followUp)), runner.attached)
    }

    @Test
    fun externalRequestsLeaveTheUnsentHomeDraftOnHome() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository()
        val runner = FakeRunner(repo, backgroundScope)
        val vm = ChatViewModel(repo, runner, backgroundScope, onDraftMoved = { _, _ -> error("unexpected handoff") })
        val file = Attachment.image("waiting.jpg")
        vm.attach(listOf(file))
        assertTrue(vm.startTyped("External prompt"))
        assertFalse(vm.moveDraftOnFollow)
        assertEquals(listOf(emptyList<Attachment>()), runner.attached)
        assertEquals(listOf(file), vm.pending.value)
        vm.newChat()
        assertEquals(listOf(file), vm.pending.value)
    }

    @Test
    fun selectSwitchesMessages() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val a = repo.createConversation("a")
        repo.addMessage(a, MessageRole.USER, "a1")
        val b = repo.createConversation("b")
        repo.addMessage(b, MessageRole.USER, "b1")
        repo.addMessage(b, MessageRole.ASSISTANT, "b2")

        vm.select(a)
        advanceUntilIdle()
        assertEquals(a, vm.current.value)
        assertEquals(listOf("a1"), vm.messages.value.map { it.text })

        vm.select(b)
        advanceUntilIdle()
        assertEquals(listOf("b1", "b2"), vm.messages.value.map { it.text })

        vm.newChat()
        advanceUntilIdle()
        assertNull(vm.current.value)
        assertTrue(vm.messages.value.isEmpty())
    }

    @Test
    fun deleteCurrentFallsBackToNewChat() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val a = repo.createConversation("a")
        repo.addMessage(a, MessageRole.USER, "a1")
        val b = repo.createConversation("b")

        vm.select(a)
        vm.delete(a)
        advanceUntilIdle()

        assertNull(vm.current.value)
        assertTrue(vm.messages.value.isEmpty())
        assertEquals(listOf(b), vm.conversations.value.map { it.id })
    }

    @Test
    fun deleteReportsTheConversationsGone() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository()
        val gone = mutableListOf<Set<Long>>()
        val vm = ChatViewModel(repo, FakeRunner(repo, backgroundScope), backgroundScope, onDeleted = { gone += it })
        val a = repo.createConversation("a")
        val b = repo.createConversation("b")
        vm.delete(a)
        advanceUntilIdle()
        vm.deleteAll()
        advanceUntilIdle()
        assertEquals(listOf(setOf(a), setOf(b)), gone)
    }

    @Test
    fun deleteOtherKeepsCurrent() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val a = repo.createConversation("a")
        val b = repo.createConversation("b")
        vm.select(a)
        vm.delete(b)
        advanceUntilIdle()
        assertEquals(a, vm.current.value)
        assertEquals(listOf(a), vm.conversations.value.map { it.id })
    }

    @Test
    fun sendWhileRunningSteers() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        vm.send("사진 정리해줘")
        advanceUntilIdle()

        vm.send("  날짜별로 ")
        advanceUntilIdle()

        assertEquals(1, runner.sent.size)
        assertEquals(listOf("날짜별로"), runner.steered)
    }

    @Test
    fun typedTextAnswersOpenAskCard() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        vm.send("사진 옮겨줘")
        runner.card.value = ChatCard.Ask("어느 앨범?", listOf("카메라"), id = 7)

        vm.send("새 앨범")

        assertEquals(listOf(7L to "새 앨범"), runner.answers)
        assertTrue(runner.steered.isEmpty())
    }

    @Test
    fun sendKeepsTheDraftWhenSteeringOrAnsweringIsAlreadyClosed() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        assertTrue(vm.send("First task"))
        runner.refuse = true
        assertFalse(vm.send("Follow-up"))
        runner.card.value = ChatCard.Ask("Which one?", emptyList(), id = 7)
        assertFalse(vm.send("My answer"))
        assertTrue(runner.answers.isEmpty())
        assertTrue(runner.steered.isEmpty())
        assertEquals(1, runner.sent.size)
    }

    @Test
    fun refusedSendReportsFalseAndDoesNotFollow() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        runner.refuse = true
        assertFalse(vm.send("작업"))
        assertNull(vm.current.value)
        runner.refuse = false
        assertTrue(vm.send("작업"))
    }

    @Test
    fun blankTextIsIgnored() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        assertFalse(vm.send("   "))
        assertTrue(runner.sent.isEmpty())
    }

    @Test
    fun runInOtherConversationIsNotLiveHere() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val a = repo.createConversation("a")
        val b = repo.createConversation("b")
        vm.select(a)
        vm.send("작업")
        advanceUntilIdle()
        assertTrue(vm.live.value)

        // Switching away mid-run must not be undone by the run.
        vm.select(b)
        advanceUntilIdle()
        assertFalse(vm.live.value)
        runner.finish("끝")
        advanceUntilIdle()
        assertEquals(b, vm.current.value)
    }

    @Test
    fun deletingRunningConversationStopsRun() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        vm.send("작업")
        advanceUntilIdle()
        vm.delete(vm.current.value!!)
        advanceUntilIdle()
        assertEquals(1, runner.stops)
        assertNull(vm.current.value)
    }

    @Test
    fun deleteAllClearsEverything() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val a = repo.createConversation("a")
        repo.createConversation("b")
        vm.select(a)
        vm.deleteAll()
        advanceUntilIdle()
        assertNull(vm.current.value)
        assertTrue(vm.conversations.value.isEmpty())
    }

    @Test
    fun homeIsNotRunningHereWhileOtherConversationRuns() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val a = repo.createConversation("a")
        vm.select(a)
        vm.send("작업")
        advanceUntilIdle()
        assertTrue(vm.runningHere.value)

        vm.newChat()
        advanceUntilIdle()
        assertFalse(vm.runningHere.value)
        // Typing on home must not silently steer the other conversation's run.
        assertFalse(vm.send("새 일"))
        assertTrue(runner.steered.isEmpty())
    }

    @Test
    fun newChatRunIsHereBeforeItsConversationExists() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        runner.createsConversation = false
        vm.send("작업")
        advanceUntilIdle()
        assertNull(vm.current.value)
        assertTrue(vm.runningHere.value)
        assertTrue(vm.send("날짜별로"))
        assertEquals(listOf("날짜별로"), runner.steered)
    }

    @Test
    fun otherConversationRunIsNotHere() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val a = repo.createConversation("a")
        val b = repo.createConversation("b")
        vm.select(a)
        vm.send("작업")
        vm.select(b)
        advanceUntilIdle()
        assertFalse(vm.runningHere.value)
        assertFalse(vm.send("지시"))
        assertTrue(runner.steered.isEmpty())
    }

    @Test
    fun anUnrelatedRunJoinsTheOneConversation() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        runner.createsConversation = false
        vm.send("작업")
        advanceUntilIdle()
        runner.endWithoutReply()
        advanceUntilIdle()

        // A later, unrelated run (e.g. the side button) joins the one conversation the user sees: its stop and
        // question card are here, with no "other chat" in between.
        val other = repo.createConversation("assist")
        runner.running.value = true
        runner.activeConversation.value = other
        advanceUntilIdle()
        assertEquals(other, vm.current.value)
        assertTrue(vm.runningHere.value)
    }

    /** A question of the run in chat A (or a routine's) is never answered by text typed in chat B. */
    @Test
    fun askCardOfAnotherConversationIsNotAnsweredHere() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val a = repo.createConversation("a")
        val b = repo.createConversation("b")
        vm.select(a)
        assertTrue(vm.send("사진 옮겨줘"))
        runner.card.value = ChatCard.Ask("어느 앨범?", listOf("카메라"), id = 3, conversationId = a)
        vm.select(b)
        assertNull(vm.cardHere.value)
        assertFalse("kept in the composer", vm.send("새 작업"))
        assertTrue(runner.answers.isEmpty())
        assertTrue(runner.steered.isEmpty())
        vm.newChat()
        assertFalse(vm.send("홈에서 쓴 글"))
        assertTrue(runner.answers.isEmpty())

        vm.select(a)
        assertEquals(3L, vm.cardHere.value?.id)
        assertTrue(vm.send("새 앨범"))
        assertEquals(listOf(3L to "새 앨범"), runner.answers)
    }

    @Test
    fun aDeletedShownConversationFallsBackToTheNewChat() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val a = repo.createConversation("a")
        vm.select(a)
        repo.delete(a)
        advanceUntilIdle()
        assertNull(vm.current.value)
        // A restored id that is already gone.
        vm.select(a)
        advanceUntilIdle()
        assertNull(vm.current.value)
    }

    /** The runner moved a run to a new conversation (its own was deleted meanwhile): the screen goes along. */
    @Test
    fun theScreenFollowsARunMovedToANewConversation() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository()
        val runner = FakeRunner(repo, backgroundScope)
        val moves = mutableListOf<Pair<Long?, Long>>()
        val vm = ChatViewModel(repo, runner, backgroundScope, onDraftMoved = { from, to -> moves += from to to })
        val a = repo.createConversation("a")
        vm.select(a)
        assertTrue(vm.send("작업"))
        val followUp = Attachment.image("next.jpg")
        vm.attach(listOf(followUp))
        repo.delete(a)
        advanceUntilIdle()
        assertEquals("kept while its run is moving", a, vm.current.value)
        val moved = repo.createConversation("작업")
        runner.activeConversation.value = moved
        advanceUntilIdle()
        assertEquals(moved, vm.current.value)
        assertEquals(listOf<Pair<Long?, Long>>(a to moved), moves)
        assertEquals(listOf(followUp), vm.pending.value)
    }

    /** Activity recreation between send and follow: the new screen follows the run again (Stop stays here). */
    @Test
    fun followingANewChatSurvivesRecreation() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        runner.createsConversation = false
        assertTrue(vm.send("새 작업"))
        assertTrue(vm.followingNew.value)
        val stale = vm.followStale

        val moves = mutableListOf<Pair<Long?, Long>>()
        val recreated = ChatViewModel(repo, runner, backgroundScope, onDraftMoved = { from, to -> moves += from to to })
        assertFalse(recreated.runningHere.value)
        recreated.resumeFollowing(stale, vm.moveDraftOnFollow)
        assertTrue(recreated.runningHere.value)
        val id = repo.createConversation("새 작업")
        runner.activeConversation.value = id
        advanceUntilIdle()
        assertEquals(id, recreated.current.value)
        assertEquals(listOf<Pair<Long?, Long>>(null to id), moves)
    }

    @Test fun longTopicOnlyLoadsTheFullHistoryInDetails() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val id = repo.createConversation("long")
        repeat(201) { repo.addMessage(id,MessageRole.USER,"turn $it") }
        assertTrue(vm.continueTopic(id))
        assertEquals(40,vm.messages.value.size)
        vm.select(id, detail = true)
        assertEquals(201,vm.messages.value.size)
        vm.showTimeline()
        assertEquals(40,vm.messages.value.size)
        assertEquals("turn 200",vm.messages.value.last().text)
    }

    @Test fun foldPaneCanStillRecoverTheLastCardBeyondTheRecentWindow() = runTest(UnconfinedTestDispatcher()) {
        val (repo, _, vm) = setup()
        val id = repo.createConversation("fold")
        repo.addMessage(id, MessageRole.ASSISTANT, "result", cards=listOf(com.phoneuse.cards.ResultsCard("past")))
        repeat(91) { repo.addMessage(id,MessageRole.USER,"turn $it") }
        vm.continueTopic(id)
        assertEquals("result",vm.messages.value.single { it.cards.isNotEmpty() }.text)
        assertEquals("turn 90",vm.messages.value.last().text)
        assertTrue(vm.messages.value.size <= 41)
    }

    /** A routine ran (and took the composer along); the user's next message continues their own topic. */
    @Test fun afterARoutineRunTheNextMessageGoesToTheUsersTopic() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository()
        val runner = FakeRunner(repo, backgroundScope)
        val routines = mutableSetOf<Long>()
        val vm = ChatViewModel(repo, runner, backgroundScope, routineTopics = { routines })
        assertTrue(vm.send("내 일"))
        advanceUntilIdle()
        val mine = vm.current.value!!
        runner.finish("했어요")
        advanceUntilIdle()

        val routine = repo.createConversation("아침 날씨")
        routines += routine
        runner.running.value = true
        runner.activeConversation.value = routine
        repo.addMessage(routine, MessageRole.USER, "[루틴 '아침 날씨' · 8:00 · 매일]\n날씨 알려줘")
        advanceUntilIdle()
        assertEquals("the routine's run is followed", routine, vm.current.value)
        assertTrue(vm.runningHere.value)
        repo.addMessage(routine, MessageRole.ASSISTANT, "맑아요")
        runner.running.value = false
        advanceUntilIdle()
        assertEquals("the composer goes back to the user's topic", mine, vm.current.value)

        assertTrue(vm.send("이어서"))
        advanceUntilIdle()
        assertEquals(mine, runner.sent.last().first)
    }

    /** A run started elsewhere (Skydive, the side button, a notification reply) is never joined by typed text. */
    @Test fun aRunStartedElsewhereIsNotJoinedByTheNextTypedMessage() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val skydive = repo.createConversation("화면 보고 해줘")
        runner.running.value = true
        runner.activeConversation.value = skydive
        repo.addMessage(skydive, MessageRole.USER, "화면 보고 해줘")
        advanceUntilIdle()
        assertEquals(skydive, vm.current.value)
        // While it runs, typed text steers it: that run is the one on screen.
        assertTrue(vm.send("왼쪽"))
        assertEquals(listOf("왼쪽"), runner.steered)
        repo.addMessage(skydive, MessageRole.ASSISTANT, "다 했어요")
        runner.running.value = false
        advanceUntilIdle()
        assertNull("no topic of the user's own yet", vm.current.value)

        assertTrue(vm.send("새 일"))
        advanceUntilIdle()
        assertEquals("a new topic, not the other run's", null, runner.sent.last().first)
        val mine = vm.current.value!!
        assertTrue(mine != skydive)
        runner.finish("네")
        advanceUntilIdle()
        assertTrue(vm.send("또"))
        assertEquals(mine, runner.sent.last().first)
    }

    /** Cold start: the newest topic that is not a routine's. */
    @Test fun coldStartContinuesTheNewestNonRoutineTopic() = runTest(UnconfinedTestDispatcher()) {
        val repo = InMemoryChatRepository()
        val mine = repo.createConversation("mine")
        repo.addMessage(mine, MessageRole.USER, "hi")
        val routine = repo.createConversation("routine")
        repo.addMessage(routine, MessageRole.ASSISTANT, "done")
        val runner = FakeRunner(repo, backgroundScope)
        val vm = ChatViewModel(repo, runner, backgroundScope, routineTopics = { setOf(routine) })
        assertTrue(vm.send("next"))
        assertEquals(mine, runner.sent.last().first)
    }

    /** The routines screen's sentence starts a new topic, and the next message follows up in it. */
    @Test fun aFollowUpToTheRoutinesSentenceJoinsItsTopic() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        vm.newChat()
        assertTrue(vm.startTyped("루틴 만들어줘: 매일 8시에 날씨"))
        advanceUntilIdle()
        val made = vm.current.value!!
        runner.finish("미리 보기예요")
        advanceUntilIdle()
        assertTrue(vm.send("7시로 바꿔줘"))
        assertEquals(made, runner.sent.last().first)
    }

    /** Too long for the model: the next message starts a new topic instead of failing again. */
    @Test fun afterAContextOverflowTheNextMessageStartsANewTopic() = runTest(UnconfinedTestDispatcher()) {
        val (_, runner, vm) = setup()
        assertTrue(vm.send("긴 대화"))
        advanceUntilIdle()
        val long = vm.current.value!!
        val overflow = com.phoneuse.model.ModelException(400, "maximum context length exceeded", code = "context_length_exceeded")
        runner.finish(com.phoneuse.agent.ModelRetry.message(overflow))
        advanceUntilIdle()
        assertTrue(vm.send("다시"))
        advanceUntilIdle()
        assertNull(runner.sent.last().first)
        assertTrue(vm.current.value != long)
    }

    /** Photos waiting in the composer stay through a run elsewhere and go with the next message. */
    @Test fun attachmentsSurviveARunThatTakesTheComposerAlong() = runTest(UnconfinedTestDispatcher()) {
        val (repo, runner, vm) = setup()
        val photo = Attachment.image("p.jpg")
        vm.attach(listOf(photo))
        val other = repo.createConversation("other")
        runner.running.value = true
        runner.activeConversation.value = other
        advanceUntilIdle()
        assertEquals(other, vm.current.value)
        assertEquals(listOf(photo), vm.pending.value)
        runner.running.value = false
        advanceUntilIdle()
        assertTrue(vm.send("이 사진"))
        assertEquals(listOf(listOf(photo)), runner.attached)
        assertTrue(vm.pending.value.isEmpty())
    }
}
