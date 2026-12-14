package org.basadrito.app

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper
import io.modelcontextprotocol.spec.McpSchema
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.*
import java.util.prefs.Preferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.database.AcademicDatabase
import org.basadrito.app.domain.academic.AcademicRepository
import org.basadrito.app.feature.settings.McpControls
import org.basadrito.app.feature.settings.McpStatus
import org.basadrito.app.mcp.*
import tools.jackson.databind.json.JsonMapper

internal class Approval(val name: String) {
    private val answer = CompletableFuture<Boolean>()

    fun answer(allow: Boolean) {
        answer.complete(allow)
    }

    fun await() = runCatching { answer.get(45, TimeUnit.SECONDS) }.getOrDefault(false)
}

internal class DesktopMcp(
    private val session: AcademicSession,
    private val database: AcademicDatabase,
    private val academic: AcademicRepository,
) : McpControls, AutoCloseable {
    private val prefs = Preferences.userRoot().node("$desktopPreferencesRoot/mcp")
    override val state =
        MutableStateFlow(
            McpStatus(
                prefs.getBoolean("enabled", false),
                prefs.getInt("port", if (desktopBeta) 3848 else 3847).coerceIn(1024, 65535),
            )
        )
    val request = MutableStateFlow<Approval?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var listener: LocalMcpServer? = null
    private var closed = false

    init {
        scope.launch { session.logins.collect { restart() } }
    }

    override fun copyUrl() {
        Toolkit.getDefaultToolkit()
            .systemClipboard
            .setContents(StringSelection(state.value.url), null)
    }

    @Synchronized
    override fun configure(enabled: Boolean, port: Int) {
        require(port in 1024..65535)
        prefs.putBoolean("enabled", enabled)
        prefs.putInt("port", port)
        state.value = McpStatus(enabled, port)
        restart()
    }

    @Synchronized
    private fun restart() {
        listener?.close()
        listener = null
        request.value?.answer(false)
        request.value = null
        val status = state.value.copy(running = false, error = null, client = null)
        state.value = status
        val login = session.currentLogin ?: return
        if (closed || !status.enabled) return
        try {
            val store = RoomStore(database, login.id)
            val server =
                LocalMcpServer(
                    status.port,
                    valid = { session.currentLogin === login },
                    approve = { pending ->
                        if (!request.compareAndSet(null, pending)) false
                        else
                            try {
                                pending.await()
                            } finally {
                                request.compareAndSet(pending, null)
                            }
                    },
                    changed = { name -> state.update { it.copy(client = name) } },
                    tools = { valid ->
                        McpTools(store, classroom = ClassroomAccess(store, academic, valid))
                    },
                )
            listener = server
            state.value = status.copy(running = true)
        } catch (_: java.io.IOException) {
            state.value = status.copy(error = "No se pudo abrir el puerto. Prueba con otro.")
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        scope.cancel()
        restart()
    }
}

/** Una conexión autorizada por vez. El identificador de sesión nunca se escribe en disco. */
internal class LocalMcpServer(
    port: Int,
    private val valid: () -> Boolean,
    private val approve: (Approval) -> Boolean,
    private val changed: (String?) -> Unit,
    private val tools: (() -> Boolean) -> McpTools,
) : AutoCloseable {
    private val mapper by lazy { JacksonMcpJsonMapper(JsonMapper.builder().build()) }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 8)
    val address
        get() = server.address

    private val worker =
        ThreadPoolExecutor(
            0,
            2,
            15,
            TimeUnit.SECONDS,
            SynchronousQueue(),
            Thread.ofPlatform().daemon().name("basadrito-mcp-", 1).factory(),
            ThreadPoolExecutor.AbortPolicy(),
        )
    @Volatile private var closed = false
    @Volatile private var token: String? = null
    private var registry =
        emptyList<io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification>()
    private val busy = java.util.concurrent.atomic.AtomicBoolean()
    private var nextPrompt = 0L
    private var expiresAt = 0L

    init {
        server.executor = worker
        server.createContext("/mcp") { exchange ->
            exchange.use {
                if (!busy.compareAndSet(false, true)) it.reply(429)
                else
                    try {
                        handle(it)
                    } catch (_: Exception) {
                        if (it.responseCode < 0) it.reply(400)
                    } finally {
                        busy.set(false)
                    }
            }
        }
        server.start()
    }

    private fun HttpExchange.reply(status: Int, body: Any? = null) {
        responseHeaders.set("Cache-Control", "no-store")
        if (body == null) return sendResponseHeaders(status, -1)
        val bytes = mapper.writeValueAsBytes(body)
        responseHeaders.set("Content-Type", "application/json")
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.write(bytes)
    }

    private fun handle(x: HttpExchange) {
        val headers = x.requestHeaders
        if (
            closed ||
                !valid() ||
                x.requestURI.rawPath != "/mcp" ||
                headers.getFirst("Host") != "127.0.0.1:${address.port}" ||
                headers.containsKey("Origin")
        )
            return x.reply(403)
        if (token != null && System.currentTimeMillis() >= expiresAt) {
            token = null
            registry = emptyList()
            changed(null)
        }
        val sid = headers.getFirst("Mcp-Session-Id")
        if (x.requestMethod == "DELETE" && sid != null && sid == token) {
            token = null
            registry = emptyList()
            changed(null)
            return x.reply(204)
        }
        if (x.requestMethod != "POST") {
            x.responseHeaders.set("Allow", "POST, DELETE")
            return x.reply(405)
        }
        if (headers.getFirst("Content-Type")?.substringBefore(';')?.trim() != "application/json")
            return x.reply(415)
        val bytes = x.requestBody.readNBytes(65537)
        if (bytes.size > 65536) return x.reply(413)
        val rpc = mapper.readValue(bytes, Map::class.java)
        val method = rpc["method"] as? String ?: return x.reply(400)
        val id = rpc["id"]
        if (
            rpc["jsonrpc"] != "2.0" ||
                (id !is String && id !is Number && !method.startsWith("notifications/"))
        )
            return x.reply(400)
        val params = rpc["params"] as? Map<*, *> ?: emptyMap<Any, Any>()
        fun answer(value: Any) =
            x.reply(200, mapOf("jsonrpc" to "2.0", "id" to id, "result" to value))
        fun error(code: Int, message: String) =
            x.reply(
                200,
                mapOf(
                    "jsonrpc" to "2.0",
                    "id" to id,
                    "error" to mapOf("code" to code, "message" to message),
                ),
            )
        if (method == "initialize") {
            if (sid != null || System.currentTimeMillis() < nextPrompt) return x.reply(409)
            val raw =
                (params["clientInfo"] as? Map<*, *>)?.get("name") as? String ?: return x.reply(400)
            val name =
                raw.take(64)
                    .filter { it.isLetterOrDigit() || it in " ._-" }
                    .trim()
                    .ifEmpty { "Desconocido" }
            nextPrompt = System.currentTimeMillis() + 5000
            if (!approve(Approval(name)) || closed || !valid()) return x.reply(403)
            val key = UUID.randomUUID().toString()
            registry = tools { !closed && valid() && token == key }.specifications()
            expiresAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(30)
            token = key
            changed(name)
            x.responseHeaders.set("Mcp-Session-Id", key)
            val version =
                params["protocolVersion"]?.takeIf {
                    it in listOf("2025-03-26", "2025-06-18", "2025-11-25")
                } ?: "2025-06-18"
            return answer(
                mapOf(
                    "protocolVersion" to version,
                    "capabilities" to mapOf("tools" to mapOf("listChanged" to false)),
                    "serverInfo" to
                        mapOf("name" to McpTools.SERVER_NAME, "version" to McpTools.SERVER_VERSION),
                    "instructions" to McpTools.INSTRUCTIONS,
                )
            )
        }
        if (sid == null || token != sid) return x.reply(404)
        expiresAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(30)
        when (method) {
            "ping" -> answer(emptyMap<String, String>())
            "tools/list" -> answer(mapOf("tools" to registry.map { it.tool() }))
            "tools/call" -> {
                val spec =
                    registry.singleOrNull { it.tool().name() == params["name"] }
                        ?: return error(-32602, "Herramienta desconocida")
                @Suppress("UNCHECKED_CAST")
                val args = params["arguments"] as? Map<String, Any> ?: emptyMap()
                val result =
                    spec
                        .callHandler()
                        .apply(null, McpSchema.CallToolRequest(spec.tool().name(), args))
                if (!closed && valid() && sid == token) answer(result) else x.reply(403)
            }
            else ->
                if (method.startsWith("notifications/")) x.reply(202)
                else error(-32601, "Método desconocido")
        }
    }

    override fun close() {
        closed = true
        token = null
        server.stop(0)
        worker.shutdownNow()
    }
}
