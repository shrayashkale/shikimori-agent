package com.phoneuse.model

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

/** At most one unused handshake per runner. Never park a socket that served a turn. An idle
 * connection has no conversation, tool descriptions, user input or previous response ID. */
internal class SocketStandby(private val scope: CoroutineScope, private val ttlMs: Long = 60_000L) {
    private var idle: ResponsesSocket? = null

    @Synchronized fun prepare(http: OkHttpClient, request: Request) {
        if (!scope.isActive || idle != null) return
        val fresh = try {
            ResponsesSocket(http, request)
        } catch (_: RuntimeException) {
            return // Optional transport setup must not fail a completed request.
        }
        idle = fresh
        scope.launch { delay(ttlMs) }.invokeOnCompletion { expire(fresh) }
    }

    @Synchronized private fun expire(socket: ResponsesSocket) {
        if (idle !== socket) return
        idle = null
        socket.close()
    }

    @Synchronized fun take(request: Request): ResponsesSocket? {
        val socket = idle ?: return null
        idle = null
        if (socket.request.url == request.url && socket.request.headers == request.headers && socket.unused()) return socket
        socket.close()
        return null
    }
}
