package com.phoneuse.live

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.*
import org.junit.Test

class GeminiLiveTest {
    @Test fun guideDeclaresOnlyPoint() {
        val setup = Json.parseToJsonElement(LiveProtocol.setup(false)).jsonObject.getValue("setup").jsonObject
        val tools = setup.getValue("tools").jsonArray.single().jsonObject.getValue("functionDeclarations").jsonArray
        assertEquals("point", tools.single().jsonObject.getValue("name").jsonPrimitive.content)
        assertEquals("BLOCKING", tools.single().jsonObject.getValue("behavior").jsonPrimitive.content)
    }

    @Test fun socketHandshakeStreamsCancellationAndReplay() = runBlocking {
        val server = MockWebServer()
        val messages = Channel<String>(10)
        val connected = CompletableDeferred<WebSocket>()
        val events = Channel<String>(10)
        val peer = object : LivePeer {
            override suspend fun stream(send: (String) -> Unit) {
                send(LiveProtocol.media(byteArrayOf(0, 1), false))
                send(LiveProtocol.media(byteArrayOf(2, 3), true))
                send(LiveProtocol.AUDIO_END)
                send(LiveProtocol.text("안녕"))
                awaitCancellation()
            }
            override fun play(pcm: ByteArray) { events.trySend(pcm.joinToString()) }
            override fun interrupt() { events.trySend("interrupt") }
            override suspend fun perform(call: LiveCall): String {
                events.send(call.id)
                if (call.id == "1") try { awaitCancellation() } finally { events.trySend("cancelled") }
                return "ok"
            }
        }
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { connected.complete(webSocket) }
            override fun onMessage(webSocket: WebSocket, text: String) { messages.trySend(text) }
        }))
        val endpoint = server.url("/live").toString()
        val job = launch { connectLive(OkHttpClient(), "mock-key", true, peer, endpoint) }
        try {
            withTimeout(8000) {
                val ws = connected.await()
                assertTrue(messages.receive().contains("models/gemini-live-1"))
                val req = server.takeRequest()
                assertEquals("mock-key", req.getHeader("x-goog-api-key"))
                assertFalse(req.path!!.contains("mock-key"))
                assertTrue(messages.tryReceive().isFailure)
                ws.send("""{"setupComplete":{}}""".encodeUtf8())
                assertTrue(messages.receive().contains("audio/pcm;rate=16000"))
                assertTrue(messages.receive().contains("image/jpeg"))
                assertTrue(messages.receive().contains("audioStreamEnd"))
                assertEquals("""{"realtimeInput":{"text":"안녕"}}""", messages.receive())
                ws.send("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AAE="}}]}}}""")
                assertEquals("0, 1", events.receive())
                fun call(id: String) = ws.send("""{"toolCall":{"functionCalls":[{"id":"$id","name":"back"}]}}""")
                call("1")
                assertEquals("1", events.receive())
                ws.send("""{"toolCallCancellation":{"ids":["1"]}}""")
                assertEquals("cancelled", events.receive())
                assertEquals("interrupt", events.receive())
                call("1")
                call("2")
                assertEquals("2", events.receive())
                val result = messages.receive()
                assertTrue(result.contains("\"id\":\"2\"") && result.contains("\"result\":\"ok\""))
                ws.send("""{"serverContent":{"interrupted":true}}""")
                assertEquals("interrupt", events.receive())
            }
        } finally {
            job.cancelAndJoin()
            server.shutdown()
        }
    }
}
