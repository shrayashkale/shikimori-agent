package com.phoneuse.mcp

import com.phoneuse.agent.RiskDeclaration
import com.phoneuse.i18n.tr
import com.phoneuse.model.ToolSpec
import com.phoneuse.risk.RiskCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

/**
 * An MCP tool as the model sees it: [exposedName] (`mcp__<server>__<tool>`) and its spec, the server's schema plus the
 * model's own risk declaration (see RiskDeclaration), which is taken out again before the call.
 */
data class ExposedTool(
    val exposedName: String,
    val server: McpServer,
    val tool: McpTool,
    val spec: ToolSpec,
    /**
     * The least this tool counts as, from the server's own annotations. They are hints from a stranger: a destructive
     * tool is a DELETE whatever the model declares, while a claim to be read-only, its name and its description
     * lower nothing and decide nothing.
     */
    val risk: RiskCategory?,
    /** What the declaration's argument names start with; not empty only when the server has such names itself. */
    val declarePrefix: String = "",
)

/**
 * Turns connected servers into model tools. Tool lists are cached per server for [ttlMs]; one client (and so one
 * MCP session) is kept per server. A server that fails or takes longer than [timeoutMs] is left out of the run.
 */
class McpRegistry(
    private val clientFor: (McpServer) -> McpClient,
    private val ttlMs: Long = 10 * 60_000L,
    private val timeoutMs: Long = 10_000L,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Entry(val key: String, val client: McpClient, var tools: List<ExposedTool>? = null, var at: Long = 0)

    private val lock = Mutex()
    private val entries = HashMap<String, Entry>()

    /** The client for [server] (shared with [tools]). */
    suspend fun client(server: McpServer): McpClient = entry(server).client

    /** All enabled servers' tools, listed in parallel; failures are reported to [onError] and skipped. */
    suspend fun tools(servers: List<McpServer>, onError: (McpServer, Exception) -> Unit = { _, _ -> }): List<ExposedTool> =
        coroutineScope {
            servers.filter { it.enabled }.map { server ->
                async {
                    try {
                        withTimeoutOrNull(timeoutMs) { toolsOf(server) } ?: run {
                            onError(server, McpException(tr("Timed out", "시간 초과")))
                            emptyList()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        onError(server, e)
                        emptyList()
                    }
                }
            }.awaitAll().flatten()
        }.let { dedupe(it) }

    /** Lists [server]'s tools now (no cache), for the connectors screen's test button. */
    suspend fun refresh(server: McpServer): List<ExposedTool> {
        val e = entry(server)
        e.tools = null
        return toolsOf(server)
    }

    /** Drops [serverId]'s client and cached tools; returns the client so its session can be closed. */
    fun forget(serverId: String): McpClient? = synchronized(entries) { entries.remove(serverId)?.client }

    private suspend fun toolsOf(server: McpServer): List<ExposedTool> {
        val e = entry(server)
        lock.withLock { e.tools?.takeIf { now() - e.at < ttlMs }?.let { return it } }
        val listed = expose(server, e.client.listTools())
        lock.withLock {
            e.tools = listed
            e.at = now()
        }
        return listed
    }

    private fun entry(server: McpServer): Entry = synchronized(entries) {
        val key = server.url
        entries[server.id]?.takeIf { it.key == key } ?: Entry(key, clientFor(server)).also { entries[server.id] = it }
    }

    companion object {
        const val MAX_TOOLS_PER_SERVER = 40
        private const val MAX_NAME = 64
        const val PREFIX = "mcp__"

        /** Whether [toolName] is an MCP tool: its description and schema were written by the server. */
        fun isMcpTool(toolName: String): Boolean = toolName.startsWith(PREFIX)
        private val NOT_NAME = Regex("[^A-Za-z0-9_]+")
        private val UNDERSCORES = Regex("_{2,}")
        private val SKIP_LABELS = setOf("mcp", "www", "api", "app", "server")

        /** One name part: runs of other characters become one underscore, no leading/trailing underscores. */
        fun part(raw: String, fallback: String): String =
            raw.replace(NOT_NAME, "_").replace(UNDERSCORES, "_").trim('_').ifEmpty { fallback }

        /** `mcp__<server>__<tool>`, only letters, digits and underscores, at most 64 characters. */
        fun toolName(server: String, tool: String): String {
            val full = PREFIX + part(server, "server") + "__" + part(tool, "tool")
            if (full.length <= MAX_NAME) return full
            // Long names keep their start and get a short hash of the whole, so two long names stay distinct.
            val hash = MessageDigest.getInstance("SHA-256").digest(full.toByteArray()).joinToString("") { "%02x".format(it) }.take(6)
            return full.take(MAX_NAME - 7) + "_" + hash
        }

        /** A short server name from its address: "https://mcp.notion.com/mcp" -> "notion". */
        fun serverName(url: String): String {
            val host = url.toHttpUrlOrNull()?.host ?: return "server"
            if (host.all { it.isDigit() || it == '.' || it == ':' } || host == "localhost") return "server"
            val labels = host.split('.').filter { it.isNotEmpty() }
            val meaningful = labels.dropLast(1).filter { it !in SKIP_LABELS && it !in COUNTRY_SECOND_LEVEL }
            return part(meaningful.firstOrNull() ?: labels.firstOrNull() ?: "server", "server").lowercase()
        }

        private val COUNTRY_SECOND_LEVEL = setOf("co", "com", "or", "go", "ne", "ac", "net", "org")

        /** [server]'s first [MAX_TOOLS_PER_SERVER] tools with unique names. */
        fun expose(server: McpServer, tools: List<McpTool>): List<ExposedTool> {
            val seen = HashSet<String>()
            val out = ArrayList<ExposedTool>()
            for (t in tools) {
                if (out.size >= MAX_TOOLS_PER_SERVER) break
                val name = toolName(server.name, t.name)
                if (!seen.add(name)) continue
                val risk = if (t.destructive == true) RiskCategory.DELETE else null
                val note = if (risk != null) " (runs only after the user confirms)" else ""
                val params = schema(t.inputSchema)
                val own = (t.inputSchema["properties"] as? JsonObject)?.keys.orEmpty()
                val prefix = generateSequence("") { "phone_$it" }.first { p -> RiskDeclaration.KEYS.none { p + it in own } }
                val omitted = if (params == null) " (argument schema omitted: too long)" else ""
                val description = "[${server.name} connector$note] " + clean(t.description).take(MAX_DESCRIPTION).ifEmpty { t.name } + omitted
                out += ExposedTool(name, server, t, ToolSpec(name, description, declaring(params ?: OPEN_SCHEMA, prefix)), risk, prefix)
            }
            return out
        }

        /** [schema] with the risk declaration added and required. */
        private fun declaring(schema: JsonObject, prefix: String): JsonObject {
            val props = (schema["properties"] as? JsonObject).orEmpty() + RiskDeclaration.props(prefix)
            val required = (schema["required"] as? JsonArray).orEmpty() + JsonPrimitive(prefix + RiskDeclaration.RISK)
            return JsonObject(schema + mapOf("properties" to JsonObject(props), "required" to JsonArray(required)))
        }

        /** Two servers may expose the same name; the later one is dropped. */
        private fun dedupe(tools: List<ExposedTool>): List<ExposedTool> {
            val seen = HashSet<String>()
            return tools.filter { seen.add(it.exposedName) }
        }

        /** Server-written text reaches every turn (and the server may change it any time): kept short. */
        const val MAX_DESCRIPTION = 300

        /** Largest serialized argument schema per tool; it is sent with every model turn. */
        const val MAX_SCHEMA_CHARS = 4_096

        /** Longest nested `description` kept in a schema; longer ones are dropped. */
        const val MAX_SCHEMA_DESCRIPTION = 300

        private val OPEN_SCHEMA = JsonObject(mapOf("type" to JsonPrimitive("object"), "properties" to JsonObject(emptyMap())))

        /** Control characters out, whitespace runs collapsed. */
        fun clean(text: String): String = text.replace(Regex("[\\p{Cntrl}\\s]+"), " ").trim()

        /**
         * The model API wants an object schema with properties; `$schema` is dropped, and so is any nested
         * `description` longer than [MAX_SCHEMA_DESCRIPTION]. Still over [MAX_SCHEMA_CHARS], all nested descriptions
         * go; still over, null (the tool is offered with an open schema). Server text there reaches every turn.
         */
        fun schema(raw: JsonObject): JsonObject? {
            val map = LinkedHashMap(raw)
            map.remove("\$schema")
            map["type"] = JsonPrimitive("object")
            if (map["properties"] !is JsonObject) map["properties"] = JsonObject(emptyMap())
            val trimmed = strip(JsonObject(map), MAX_SCHEMA_DESCRIPTION) as JsonObject
            if (trimmed.toString().length <= MAX_SCHEMA_CHARS) return trimmed
            val bare = strip(trimmed, 0) as JsonObject
            return bare.takeIf { it.toString().length <= MAX_SCHEMA_CHARS }
        }

        /** Drops `description` strings longer than [max] (all of them at 0) at every level; also `$comment`/`examples`. */
        private fun strip(e: JsonElement, max: Int): JsonElement = when (e) {
            is JsonObject -> JsonObject(
                e.filter { (k, v) ->
                    k != "\$comment" && k != "examples" &&
                        !(k == "description" && v is JsonPrimitive && v.isString && (max == 0 || v.content.length > max))
                }.mapValues { (k, v) -> if (k == "properties" || k != "description") strip(v, max) else v },
            )
            is JsonArray -> JsonArray(e.map { strip(it, max) })
            else -> e
        }
    }
}
