package com.phoneuse.connectors

import com.phoneuse.agent.FakeUserGate
import com.phoneuse.mcp.McpException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.util.Collections
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

/**
 * The whole custom-server path as the app runs it, over https: add a server that answers 401 → discovery from its
 * WWW-Authenticate (the metadata is shaped like Notion's real one) → dynamic registration → browser login through the
 * loopback redirect → token exchange → tools listed with the bearer → a tool call → refresh when the token expires.
 */
class McpOAuthFlowTest {
    private lateinit var server: MockWebServer
    private lateinit var http: OkHttpClient
    private val secrets = HashMap<String, String>()
    private val seen: MutableList<String> = Collections.synchronizedList(ArrayList())
    private val tokenForms: MutableList<String> = Collections.synchronizedList(ArrayList())
    private var clock = 1_000L

    @Before fun setUp() {
        val keytool = File(System.getProperty("java.home"), "bin/keytool")
        assumeTrue("keytool is needed for a test certificate", keytool.canExecute())
        val dir = Files.createTempDirectory("mcp-tls").toFile()
        val ks = File(dir, "t.p12")
        val p = ProcessBuilder(
            keytool.path, "-genkeypair", "-alias", "t", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=localhost",
            "-ext", "SAN=dns:localhost,ip:127.0.0.1", "-validity", "2", "-storetype", "PKCS12",
            "-keystore", ks.path, "-storepass", "testpass", "-keypass", "testpass",
        ).redirectErrorStream(true).start()
        assertTrue(p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0)
        val store = KeyStore.getInstance("PKCS12").apply { ks.inputStream().use { load(it, "testpass".toCharArray()) } }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, "testpass".toCharArray()) }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, tmf.trustManagers, null) }
        dir.deleteRecursively()

        server = MockWebServer()
        server.useHttps(ctx.socketFactory, false)
        server.dispatcher = Mcp()
        server.start()
        http = OkHttpClient.Builder().sslSocketFactory(ctx.socketFactory, tmf.trustManagers.single() as X509TrustManager).build()
    }

    @After fun tearDown() {
        if (::server.isInitialized) server.shutdown()
    }

    private val origin get() = server.url("/").toString().trimEnd('/')
    private val mcpUrl get() = "$origin/mcp"

    /** An MCP server behind OAuth; tokens "at1" (from the code) and "at2" (from the refresh) are accepted. */
    private inner class Mcp : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.requestUrl!!.encodedPath
            val body = request.body.readUtf8()
            val json = { s: String -> MockResponse().setHeader("Content-Type", "application/json").setBody(s) }
            when (path) {
                "/.well-known/oauth-protected-resource/mcp" -> return json(
                    """{"resource":"$mcpUrl","authorization_servers":["$origin"],"scopes_supported":["default"],"bearer_methods_supported":["header"]}""",
                )
                "/.well-known/oauth-authorization-server" -> return json(
                    """{"issuer":"$origin","authorization_endpoint":"$origin/authorize","token_endpoint":"$origin/token",
                       "registration_endpoint":"$origin/register","code_challenge_methods_supported":["S256"],
                       "token_endpoint_auth_methods_supported":["none"]}""",
                )
                "/register" -> {
                    seen += "register"
                    return json("""{"client_id":"client-1"}""")
                }
                "/token" -> {
                    tokenForms += body
                    return when {
                        "grant_type=authorization_code" in body && "code=the-code" in body ->
                            json("""{"access_token":"at1","refresh_token":"rt1","expires_in":3600}""")
                        "grant_type=refresh_token" in body && "refresh_token=rt1" in body ->
                            json("""{"access_token":"at2","expires_in":3600}""")
                        else -> MockResponse().setResponseCode(400).setBody("""{"error":"invalid_grant"}""")
                    }
                }
            }
            if (path != "/mcp") return MockResponse().setResponseCode(404)
            val auth = request.getHeader("Authorization")
            if (auth != "Bearer at1" && auth != "Bearer at2") {
                return MockResponse().setResponseCode(401)
                    .setHeader("WWW-Authenticate", """Bearer realm="OAuth", resource_metadata="$origin/.well-known/oauth-protected-resource/mcp", scope="default"""")
            }
            if (request.method == "DELETE") return MockResponse().setResponseCode(200)
            val method = Regex(""""method":"([^"]+)"""").find(body)?.groupValues?.get(1)
            seen += "$method ${auth.removePrefix("Bearer ")}"
            val id = Regex(""""id":(\d+)""").find(body)?.groupValues?.get(1)
            val result = when (method) {
                "initialize" -> """{"protocolVersion":"2025-06-18","capabilities":{"tools":{}},"serverInfo":{"name":"t","version":"1"}}"""
                "notifications/initialized" -> return MockResponse().setResponseCode(202)
                "tools/list" -> """{"tools":[{"name":"notion-search","description":"Search pages","inputSchema":{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}},
                                  {"name":"notion-fetch","description":"Fetch a page","annotations":{"readOnlyHint":true}}]}"""
                "tools/call" -> """{"content":[{"type":"text","text":"found: ${Regex(""""query":"([^"]*)"""").find(body)?.groupValues?.get(1)}"}]}"""
                else -> return MockResponse().setResponseCode(400)
            }
            // Answer as an SSE stream, as many servers do.
            return MockResponse().setHeader("Content-Type", "text/event-stream").setHeader("Mcp-Session-Id", "sess-1")
                .setBody("event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":$id,\"result\":${result.replace(Regex("\\s*\n\\s*"), " ")}}\n\n")
        }
    }

    /** Plays the browser: checks the authorize URL, then follows the redirect with a code, as the provider would. */
    private val authorizeUrls: MutableList<String> = Collections.synchronizedList(ArrayList())
    private val browser: (String) -> Unit = { url ->
        authorizeUrls += url
        val u = url.toHttpUrl()
        val redirect = u.queryParameter("redirect_uri")!!.toHttpUrl().newBuilder()
            .addQueryParameter("code", "the-code").addQueryParameter("state", u.queryParameter("state")).build()
        thread { OkHttpClient().newCall(Request.Builder().url(redirect).build()).execute().close() }
    }

    @Test fun addLoginListCallAndRefresh() = runBlocking {
        val store = ConnectorStore(read = { secrets[it] }, write = { k, v -> if (v == null) secrets.remove(k) else secrets[k] = v })
        val connectors = Connectors(http, store, now = { clock })

        // 1. Adding answers "sign-in needed" (401) and keeps the server.
        val (added, count) = connectors.addServer(mcpUrl, null)
        assertEquals(-1, count)
        assertEquals(1, store.servers.value.size)

        // 2. Login: one registration, one browser trip, one code exchange; then the tools are listed with the bearer.
        assertEquals(2, connectors.login(added.id, browser))
        assertEquals(listOf("register"), seen.filter { it == "register" })
        assertEquals(1, authorizeUrls.size)
        val authorize = authorizeUrls.single().toHttpUrl()
        assertEquals("/authorize", authorize.encodedPath)
        assertEquals("client-1", authorize.queryParameter("client_id"))
        assertEquals("S256", authorize.queryParameter("code_challenge_method"))
        assertEquals(mcpUrl, authorize.queryParameter("resource"))
        assertEquals("default", authorize.queryParameter("scope"))
        assertTrue(authorize.queryParameter("redirect_uri")!!.matches(Regex("""http://127\.0\.0\.1:\d+/callback""")))
        val exchange = tokenForms.single()
        assertTrue(exchange, "code_verifier=" in exchange && "client_id=client-1" in exchange)
        val saved = store.servers.value.single().oauth
        assertNotNull(saved)
        assertEquals("at1", saved!!.tokens.accessToken)
        assertTrue(seen.contains("tools/list at1"))

        // 3. A run gets the tools and a call reaches the server with the token and session.
        val run = connectors.forRun()!!
        assertTrue(run.specs.map { it.name }.toString(), run.handles("mcp__server__notion_search"))
        val args = Json.parseToJsonElement("""{"query":"회의록","risk":"none"}""") as JsonObject
        assertEquals("found: 회의록", run.call("mcp__server__notion_search", args, FakeUserGate()).output)
        assertTrue(seen.contains("tools/call at1"))

        // 4. Near expiry the token is refreshed (saved) before the call; the refresh token is kept.
        clock += 3_600
        assertEquals("found: x", run.call("mcp__server__notion_search", Json.parseToJsonElement("""{"query":"x","risk":"none"}""") as JsonObject, FakeUserGate()).output)
        assertTrue(seen.toString(), seen.contains("tools/call at2"))
        assertEquals("at2", store.servers.value.single().oauth!!.tokens.accessToken)
        assertEquals("rt1", store.servers.value.single().oauth!!.tokens.refreshToken)
    }

    @Test fun aServerThatOnlyEverSays401IsKeptForLogin() = runBlocking {
        val store = ConnectorStore(read = { secrets[it] }, write = { k, v -> if (v == null) secrets.remove(k) else secrets[k] = v })
        val connectors = Connectors(http, store, now = { clock })
        val (added, _) = connectors.addServer(mcpUrl, "wrong-token")
        val e = runCatching { connectors.testServer(added.id) }.exceptionOrNull()
        assertTrue(e.toString(), e is McpException && e.status == 401)
    }
}
