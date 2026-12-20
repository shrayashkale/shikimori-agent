package com.phoneuse.model

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class SocketStandbyTest {
    @Test fun handshakeIsSingleUseBoundToEndpointAndCredentialsAndExpires() = runTest {
        val server = MockWebServer()
        server.start()
        val req = Request.Builder().url(server.url("/responses")).header("Authorization", "Bearer a").build()
        val http = OkHttpClient()
        val standby = SocketStandby(this, 1000L)
        fun prepare() {
            server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {}))
            standby.prepare(http, req)
            standby.prepare(http, req)
            val sent = checkNotNull(server.takeRequest(3, TimeUnit.SECONDS))
            assertEquals(0L, sent.bodySize)
        }
        try {
            prepare()
            val first = checkNotNull(standby.take(req))
            assertTrue(first.unused())
            first.close()
            assertNull(standby.take(req))
            prepare()
            assertNull(standby.take(req.newBuilder().header("Authorization", "Bearer b").build()))
            prepare()
            assertNull(standby.take(req.newBuilder().url(server.url("/different")).build()))
            prepare()
            advanceTimeBy(1001)
            runCurrent()
            assertNull(standby.take(req))
            assertEquals(4, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
