package com.phoneuse.model

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException

/** Owned by one serial agent loop. Never share a socket or its server-side context between runs. */
internal class ResponsesSocket(http: OkHttpClient, val request: Request) : WebSocketListener() {
    private val frames = Channel<String>(256)
    @Volatile private var pristine = true
    private val socket = http.newWebSocket(request, this)
    fun unused() = pristine
    private val idleMs = http.readTimeoutMillis.toLong().takeIf { it > 0 } ?: 90_000L
    private var previousId: String? = null
    private var prefix: List<JsonElement> = emptyList()

    override fun onMessage(webSocket: WebSocket, text: String) {
        pristine = false
        if (!frames.trySend(text).isSuccess) {
            frames.close()
            webSocket.cancel()
        }
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        pristine = false
        frames.close()
        webSocket.close(1000, null)
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        pristine = false
        frames.close()
    }

    fun close() {
        frames.cancel()
        socket.cancel()
        prefix = emptyList()
        previousId = null
    }

    /** A trimmed image, changed reminder or speculative restart invalidates the entire continuation. */
    fun start(body: JsonObject): Boolean {
        pristine = false
        val fields = (body - "stream").toMutableMap()
        fields["type"] = JsonPrimitive("response.create")
        val input = body.getValue("input").jsonArray
        val id = previousId
        val delta = id != null && input.size > prefix.size && input.subList(0, prefix.size) == prefix &&
            (input[prefix.size] as? JsonObject)?.get("type") == JsonPrimitive("function_call_output")
        if (delta) {
            fields["previous_response_id"] = JsonPrimitive(id)
            fields["input"] = JsonArray(input.drop(prefix.size))
        }
        previousId = null
        prefix = emptyList()
        if (!socket.send(JsonObject(fields).toString())) throw IOException("WebSocket unavailable")
        return delta
    }

    fun remember(id: String, body: JsonObject, output: List<JsonElement>) {
        prefix = body.getValue("input").jsonArray + output
        previousId = id
    }

    suspend fun receive(): String = withTimeoutOrNull(idleMs) { frames.receiveCatching().getOrNull() }
        ?: throw IOException("WebSocket closed or idle")
}
