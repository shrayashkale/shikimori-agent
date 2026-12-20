package com.phoneuse.app

import com.phoneuse.auth.PlanModels
import com.phoneuse.model.ModelException
import com.phoneuse.model.ModelFailure
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KeyRejectedTest {
    private val http = OkHttpClient()

    @Test fun unauthorizedAndForbiddenAreRejections() {
        assertTrue(ModelProviders.keyRejected(ModelException(401, "x")))
        assertTrue(ModelProviders.keyRejected(ModelException(403, "x")))
        assertFalse(ModelProviders.keyRejected(ModelException(500, "x")))
        assertFalse(ModelProviders.keyRejected(ModelException(null, "Network error")))
        assertFalse(ModelProviders.keyRejected(ModelException(429, "API key not valid")))
    }

    @Test fun geminiBadKeyIsA400ThatCountsAsRejected() {
        val body = """[{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}]"""
        assertTrue(ModelProviders.keyRejected(ModelException(400, body)))
        assertTrue(ModelProviders.keyRejected(ModelException(400, """{"reason":"API_KEY_INVALID"}""")))
        assertFalse(ModelProviders.keyRejected(ModelException(400, """{"error":"bad request"}""")))
    }

    private fun listFailure(server: MockWebServer): ModelException = runBlocking {
        try {
            PlanModels.list(http, "sk-test", server.url("/v1/").toString())
            fail("expected a failure")
            throw AssertionError()
        } catch (e: ModelException) {
            e
        }
    }

    @Test fun openAiRefusedKeyIsAModelExceptionNotANetworkError() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"code":"invalid_api_key"}}"""))
            val e = listFailure(server)
            assertEquals(401, e.status)
            assertTrue(ModelProviders.keyRejected(e))
        }
    }

    @Test fun openAiServerErrorKeepsItsStatusAndIsNotARejection() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setBody("busy"))
            val e = listFailure(server)
            assertEquals(503, e.status)
            assertFalse(ModelProviders.keyRejected(e))
        }
    }

    @Test fun unreachableServerIsANetworkFailure() {
        val server = MockWebServer()
        server.start()
        val url = server.url("/v1/").toString()
        server.shutdown()
        val e = runBlocking {
            try {
                PlanModels.list(http, "sk-test", url)
                null
            } catch (e: ModelException) {
                e
            }
        }
        assertNull(e!!.status)
        assertEquals(ModelFailure.NETWORK, e.failure)
    }

    @Test fun listedModelsStillParse() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"gpt-6"},{"id":"gpt-6-mini"}]}"""))
            assertEquals(listOf("gpt-6", "gpt-6-mini"), runBlocking { PlanModels.list(http, "sk-test", server.url("/v1/").toString()) })
        }
    }
}
