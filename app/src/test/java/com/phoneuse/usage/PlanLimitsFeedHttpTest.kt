package com.phoneuse.usage

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The plan's limits are read from real HTTP responses: a streamed POST and the WebSocket handshake. */
class PlanLimitsFeedHttpTest {
    private val server = MockWebServer()

    @After
    fun tearDown() {
        PlanLimitsFeed.clear()
        server.shutdown()
    }

    @Test
    fun readsLimitsFromAnHttpResponse() {
        server.enqueue(
            MockResponse().setBody("data: {}\n\n")
                .addHeader("x-codex-primary-used-percent", "42")
                .addHeader("x-codex-primary-window-minutes", "300")
                .addHeader("x-codex-secondary-used-percent", "18")
                .addHeader("x-codex-secondary-window-minutes", "10080"),
        )
        server.start()
        PlanLimitsFeed.clear()
        val http = PlanLimitsFeed.watching(OkHttpClient())
        http.newCall(Request.Builder().url(server.url("/v1/responses")).build()).execute().use { it.body?.string() }
        val l = PlanLimitsFeed.latest.value!!
        assertEquals(42, l.fiveHour!!.percent(System.currentTimeMillis()))
        assertEquals(18, l.weekly!!.percent(System.currentTimeMillis()))
    }

    @Test
    fun aResponseWithoutLimitsLeavesTheLastOnes() {
        server.enqueue(MockResponse().setBody("ok"))
        server.start()
        PlanLimitsFeed.clear()
        PlanLimitsFeed.watching(OkHttpClient()).newCall(Request.Builder().url(server.url("/")).build()).execute().close()
        assertNull(PlanLimitsFeed.latest.value)
    }

    @Test
    fun readsLimitsFromTheWebSocketHandshake() {
        server.enqueue(
            MockResponse().addHeader("x-codex-primary-used-percent", "7")
                .withWebSocketUpgrade(object : WebSocketListener() {
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                    }
                }),
        )
        server.start()
        PlanLimitsFeed.clear()
        val open = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val ws = PlanLimitsFeed.watching(OkHttpClient()).newWebSocket(
            Request.Builder().url(server.url("/v1/responses")).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) = open.countDown()
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = closed.countDown()
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = closed.countDown()
            },
        )
        assertTrue(open.await(5, TimeUnit.SECONDS))
        ws.close(1000, null)
        // Both sides finish the close handshake, so the server shuts down cleanly.
        closed.await(5, TimeUnit.SECONDS)
        assertEquals(7, PlanLimitsFeed.latest.value!!.primary!!.percent(System.currentTimeMillis()))
    }
}
