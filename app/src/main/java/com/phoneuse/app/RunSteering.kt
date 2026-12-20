package com.phoneuse.app

import com.phoneuse.agent.SteeringQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Only accepted user input belongs in history, even if Stop arrives before the loop drains it. */
internal class RunSteering(
    private val runnerScope: CoroutineScope,
    private val save: suspend (String) -> Unit,
) {
    val queue = SteeringQueue()
    private var lastWrite: Job? = null

    // Queue order is also chat order. Never wait for storage on the sender's thread.
    @Synchronized
    fun post(text: String): Boolean {
        if (!queue.post(text)) return false
        val previous = lastWrite
        lastWrite = runnerScope.launch {
            previous?.join()
            save(text)
        }
        return true
    }

    /** The runner scope outlives this run. Seal admission before waiting for its last write. */
    suspend fun finish() {
        val pending = synchronized(this) {
            queue.close()
            lastWrite
        }
        pending?.join()
    }
}
