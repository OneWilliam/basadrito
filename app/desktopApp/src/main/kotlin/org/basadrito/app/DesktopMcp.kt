package org.basadrito.app

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper
import io.modelcontextprotocol.spec.McpSchema
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import java.util.concurrent.*
import java.util.prefs.Preferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.database.AcademicDatabase
import org.basadrito.app.domain.academic.AcademicRepository
import org.basadrito.app.feature.settings.McpClient
import org.basadrito.app.feature.settings.McpControls
import org.basadrito.app.feature.settings.McpStatus
import org.basadrito.app.feature.settings.mcpTools
import org.basadrito.app.mcp.*
import tools.jackson.databind.json.JsonMapper

internal class Approval(val name: String) {
    @Volatile var grant: String? = null
    private val answer = CompletableFuture<Boolean>()

    fun answer(allow: Boolean) {
        answer.complete(allow)
    }

    fun await() = runCatching { answer.get(45, TimeUnit.SECONDS) }.getOrDefault(false)
}

private fun digest(value: String) =
    Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))

internal class IssuedKey(val id: String, val name: String, val secret: String)

internal class McpGrants(root: Preferences, account: String) {
    private val prefs = root.node(digest(account))
    private val permissions = prefs.node("permissions")
    private val scopes = ConcurrentHashMap<String, Set<String>>()
    private val entries = ConcurrentHashMap<String, Pair<String, String>>()

    init {
        for (id in prefs.keys()) {
            scopes[id] =
                permissions.get(id, null)?.split(",")?.intersect(mcpTools.keys) ?: mcpTools.keys
            val record = prefs.get(id, "").split(':', limit = 2)
            if (record.size == 2) entries[id] = record[0] to record[1]
        }
    }

    fun clients() =
        entries
            .map { McpClient(it.key, it.value.second, true, allowed = allowed(it.key)) }
            .sortedBy { it.name }

    @Synchronized
    fun issue(label: String): IssuedKey {
        val name = label.filterNot(Char::isISOControl).trim().take(64)
        require(name.isNotBlank() && entries.size < 32)
        val id = UUID.randomUUID().toString()
        val secret =
            Base64.getUrlEncoder().withoutPadding().encodeToString(SecureRandom().generateSeed(32))
        val hash = digest(secret)
        setTools(id, mcpTools.keys)
        prefs.put(id, "$hash:$name")
        prefs.flush()
        entries[id] = hash to name
        return IssuedKey(id, name, secret)
    }

    fun match(secret: String): String? {
        if (secret.length != 43) return null
        val hash = digest(secret)
        return entries.entries.firstOrNull { it.value.first == hash }?.key
    }

    fun allowed(id: String): Set<String> = scopes[id].orEmpty()

    @Synchronized
    fun setTools(id: String, allowed: Set<String>) {
        val selected = allowed.intersect(mcpTools.keys)
        permissions.put(id, selected.joinToString(","))
        permissions.flush()
        scopes[id] = selected
    }

    fun contains(id: String) = entries.containsKey(id)

    @Synchronized
    fun revoke(id: String) {
        entries.remove(id)
        scopes.remove(id)
        permissions.remove(id)
        prefs.remove(id)
        prefs.flush()
    }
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
    @Volatile private var grants: McpGrants? = null
    @Volatile private var owner: AcademicSession.Login? = null
    val issued = MutableStateFlow<IssuedKey?>(null)

    @Synchronized
    override fun addClient(name: String): Boolean {
        val access = grants ?: return false
        if (session.currentLogin !== owner || issued.value != null) return false
        val key = runCatching { access.issue(name) }.getOrNull() ?: return false
        issued.value = key
        listener?.publish() ?: state.update { it.copy(clients = access.clients()) }
        return true
    }

    @Synchronized
    fun rememberClient(pending: Approval): Boolean {
        if (request.value !== pending || !addClient(pending.name)) return false
        pending.grant = issued.value?.id
        pending.answer(true)
        return true
    }

    fun copySecret(key: IssuedKey) {
        if (issued.value === key && session.currentLogin === owner)
            Toolkit.getDefaultToolkit()
                .systemClipboard
                .setContents(StringSelection(key.secret), null)
    }

    @Synchronized
    override fun setTools(id: String, allowed: Set<String>) {
        val access = grants ?: return
        if (session.currentLogin !== owner) return
        try {
            if (access.contains(id)) access.setTools(id, allowed)
            else listener?.setTemporaryTools(id, allowed)
            listener?.publish() ?: state.update { it.copy(clients = access.clients()) }
        } catch (_: java.util.prefs.BackingStoreException) {
            state.update { it.copy(error = "No se pudo guardar el cambio de permisos.") }
        }
    }

    @Synchronized
    override fun revoke(id: String) {
        val access = grants ?: return
        if (session.currentLogin !== owner) return
        if (issued.value?.id == id) issued.value = null
        val failed = runCatching { access.revoke(id) }.isFailure
        listener?.disconnect(id) ?: state.update { it.copy(clients = access.clients()) }
        if (failed)
            state.update {
                it.copy(
                    error =
                        "No se pudo guardar la revocación. Desactiva el servidor y revisa los permisos."
                )
            }
    }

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
        issued.value = null
        grants = null
        owner = session.currentLogin
        val status = McpStatus(state.value.enabled, state.value.port)
        state.value = status
        val login = owner ?: return
        if (closed) return
        try {
            val access = McpGrants(prefs.node("clients"), login.id.value)
            grants = access
            state.value = status.copy(clients = access.clients(), signedIn = true)
            if (!status.enabled) return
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
                    grants = access,
                    changed = { clients ->
                        state.update {
                            if (session.currentLogin === login && grants === access)
                                it.copy(clients = clients)
                            else it
                        }
                    },
                    tools = { valid ->
                        McpTools(store, classroom = ClassroomAccess(store, academic, valid))
                    },
                )
            listener = server
            state.update { it.copy(running = true) }
        } catch (_: java.io.IOException) {
            state.update { it.copy(error = "No se pudo abrir el puerto. Prueba con otro.") }
        } catch (_: java.util.prefs.BackingStoreException) {
            state.value = status.copy(error = "No se pudieron leer los permisos locales.")
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        scope.cancel()
        restart()
    }
}

internal class McpBudget(private val clock: () -> Long = System::nanoTime) {
    private var last = clock()
    private var available = 30.0

    @Synchronized
    fun take(): Boolean {
        val now = clock()
        available = minOf(30.0, available + (now - last).coerceAtLeast(0L) / 500_000_000.0)
        last = now
        if (available < 1.0) return false
        available -= 1.0
        return true
    }
}

internal class LocalMcpServer(
    port: Int,
    private val valid: () -> Boolean,
    private val approve: (Approval) -> Boolean,
    private val changed: (List<McpClient>) -> Unit,
    private val tools: (() -> Boolean) -> McpTools,
    private val grants: McpGrants? = null,
) : AutoCloseable {
    private val mapper by lazy { JacksonMcpJsonMapper(JsonMapper.builder().build()) }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 8)
    val address
        get() = server.address

    private val worker =
        ThreadPoolExecutor(
            4,
            4,
            15,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(16),
            Thread.ofPlatform().daemon().name("basadrito-mcp-", 1).factory(),
            ThreadPoolExecutor.AbortPolicy(),
        )
    @Volatile private var closed = false

    private class Link(
        val id: String,
        val name: String,
        val permanent: Boolean,
        val bearer: Boolean,
        val registry: List<io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification>,
    ) {
        @Volatile var allowed: Set<String> = mcpTools.keys
        @Volatile var last = System.currentTimeMillis()
        @Volatile var tool: String? = null
    }

    private val budgets = ConcurrentHashMap<String, McpBudget>()

    private fun allowed(link: Link) =
        if (link.permanent) grants?.allowed(link.id).orEmpty() else link.allowed

    fun setTemporaryTools(id: String, selected: Set<String>) {
        links.values
            .filter { !it.permanent && it.id == id }
            .forEach { it.allowed = selected.intersect(mcpTools.keys) }
    }

    private val links = ConcurrentHashMap<String, Link>()
    private val time = DateTimeFormatter.ofPattern("dd/MM HH:mm")
    @Volatile private var nextPrompt = 0L
    private val prompting = java.util.concurrent.atomic.AtomicBoolean()

    @Synchronized
    fun publish() {
        if (closed) return
        val clients = grants?.clients()?.associateBy { it.id }?.toMutableMap() ?: mutableMapOf()
        for ((id, sessions) in links.values.groupBy { it.id }) {
            val latest = sessions.maxBy { it.last }
            val date =
                LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(latest.last),
                    java.time.ZoneId.systemDefault(),
                )
            clients[id] =
                McpClient(
                    id,
                    clients[id]?.name ?: latest.name,
                    latest.permanent,
                    sessions.size,
                    date.format(time),
                    latest.tool,
                    allowed(latest),
                )
        }
        changed(clients.values.sortedByDescending { it.sessions > 0 })
    }

    @Synchronized
    fun disconnect(id: String) {
        budgets.remove(id)
        links.entries.removeIf { it.value.id == id }
        publish()
    }

    private fun authorized(key: String): Boolean {
        val link = links[key] ?: return false
        return !closed && valid() && (!link.permanent || grants?.contains(link.id) == true)
    }

    init {
        worker.allowCoreThreadTimeOut(true)
        server.executor = worker
        server.createContext("/mcp") { exchange ->
            exchange.use {
                try {
                    handle(it)
                } catch (_: Exception) {
                    if (it.responseCode < 0) it.reply(400)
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
        val auth = headers.getFirst("Authorization")
        val remembered =
            if (auth == null) null
            else {
                if (!auth.startsWith("Bearer ", ignoreCase = true)) return x.reply(401)
                grants?.match(auth.substring(7)) ?: return x.reply(401)
            }
        val sid = headers.getFirst("Mcp-Session-Id")
        val link = sid?.let { links[it] }
        if (
            link != null &&
                ((link.bearer && remembered == null) ||
                    (remembered != null && remembered != link.id))
        )
            return x.reply(403)
        if (x.requestMethod == "DELETE") {
            if (sid == null || link == null || !links.remove(sid, link)) return x.reply(404)
            publish()
            if (!link.permanent) budgets.remove(link.id)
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
            if (sid != null) return x.reply(409)
            val raw =
                (params["clientInfo"] as? Map<*, *>)?.get("name") as? String ?: return x.reply(400)
            val name =
                raw.take(64)
                    .filter { it.isLetterOrDigit() || it in " ._-" }
                    .trim()
                    .ifEmpty { "Desconocido" }
            val pending = Approval(name)
            if (remembered == null) {
                if (grants?.clients()?.any { it.name.equals(name, ignoreCase = true) } == true)
                    return x.reply(401)
                if (
                    System.currentTimeMillis() < nextPrompt || !prompting.compareAndSet(false, true)
                )
                    return x.reply(429)
                try {
                    if (!approve(pending)) {
                        nextPrompt = System.currentTimeMillis() + 5000
                        return x.reply(403)
                    }
                } finally {
                    prompting.set(false)
                }
            }
            val grant = remembered ?: pending.grant
            val key = UUID.randomUUID().toString()
            synchronized(this) {
                if (closed || !valid() || (grant != null && grants?.contains(grant) != true))
                    return x.reply(403)
                if (links.size >= 32) {
                    val oldest =
                        links.entries
                            .filter { grant != null && it.value.id == grant }
                            .minByOrNull { it.value.last } ?: return x.reply(429)
                    links.remove(oldest.key)
                }
                links[key] =
                    Link(
                        grant ?: UUID.randomUUID().toString(),
                        name,
                        grant != null,
                        remembered != null,
                        tools { authorized(key) }.specifications(),
                    )
                publish()
            }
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
        if (sid == null || link == null || !authorized(sid)) return x.reply(404)
        link.last = System.currentTimeMillis()
        val registry = link.registry.filter { it.tool().name() in allowed(link) }
        publish()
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
                    synchronized(link) {
                        if (!authorized(sid)) return x.reply(403)
                        if (spec.tool().name() !in allowed(link))
                            return error(-32602, "Herramienta no disponible")
                        if (!budgets.computeIfAbsent(link.id) { McpBudget() }.take()) {
                            x.responseHeaders.set("Retry-After", "1")
                            return x.reply(429)
                        }
                        link.tool = spec.tool().name()
                        publish()
                        spec
                            .callHandler()
                            .apply(null, McpSchema.CallToolRequest(spec.tool().name(), args))
                    }
                if (authorized(sid) && spec.tool().name() in allowed(link)) answer(result)
                else x.reply(403)
            }
            else ->
                if (method.startsWith("notifications/")) x.reply(202)
                else error(-32601, "Método desconocido")
        }
    }

    override fun close() {
        closed = true
        links.clear()
        server.stop(0)
        worker.shutdownNow()
    }
}
