package com.phoneuse.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunSteeringTest {
    @Test fun writesStartBeforeDrainAndCannotOvertakeASlowWrite() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val allowFirst = CompletableDeferred<Unit>()
        val saved = mutableListOf<String>()
        val updates = RunSteering(this) {
            if (it == "one") {
                firstStarted.complete(Unit)
                allowFirst.await()
            }
            saved += it
        }
        assertTrue(updates.post("one"))
        withTimeout(3000) { firstStarted.await() }
        assertTrue(updates.post("two"))
        assertTrue(updates.post("two"))
        val expected = listOf("one", "two", "two")
        assertEquals(expected, updates.queue.drain())
        assertTrue(updates.queue.closeIfEmpty())
        assertFalse(updates.post("rejected"))
        val finish = launch(start = CoroutineStart.UNDISPATCHED) { updates.finish() }
        assertFalse(finish.isCompleted)
        allowFirst.complete(Unit)
        finish.join()
        assertEquals(expected, saved)
    }

    @Test fun stopBeforeDrainStillWritesBeforeReplyAndRejectsLateInput() = runBlocking {
        val saved = mutableListOf<String>()
        val updates = RunSteering(this) { saved += it }
        val run = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) {
                    updates.finish()
                    saved += "stopped"
                }
            }
        }
        assertTrue(updates.post("change"))
        run.cancelAndJoin()
        assertFalse(updates.post("late"))
        updates.finish()
        assertEquals(listOf("change", "stopped"), saved)
    }

    @Test fun concurrentSendersAndFinishAgreeOnExactlyWhichInputsWereAccepted() = runBlocking {
        val saved = mutableListOf<String>()
        val updates = RunSteering(this) { saved += it }
        assertTrue(updates.post("initial"))
        val posts = (1..64).map { i -> async(Dispatchers.Default) { updates.post(i.toString()) } }
        val close = launch(Dispatchers.Default) { updates.finish() }
        val accepted = posts.awaitAll().count { it }
        close.join()
        assertEquals(1 + accepted, saved.size)
        assertEquals(updates.queue.drain(), saved)
    }
}
