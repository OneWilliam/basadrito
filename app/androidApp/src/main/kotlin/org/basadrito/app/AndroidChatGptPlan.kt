package org.basadrito.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.security.SecureRandom
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.basadrito.app.ChatGptOAuthProtocol.Callback
import org.basadrito.app.feature.tools.ConsultantChatGptConnection
import org.json.JSONArray
import org.json.JSONObject

/** Direct open-source sign-in. The academic backend never receives OpenAI credentials. */
internal class AndroidChatGptPlan(context: Context) {
    private val app = context.applicationContext
    private val storage = AndroidConsultantHistory(app)
    private val authLock = Mutex()
    private val secure = SecureRandom()
    private val sessions = mutableMapOf<String, Session>()

    private class Session(val token: String, val expires: Long, val model: String) {
        @Volatile var paused = false
    }

    private fun random() = ChatGptOAuthProtocol.encode(ByteArray(32).also(secure::nextBytes))
    private fun scope(account: String) = "chatgpt-registration:$account"
    private fun now() = System.currentTimeMillis() / 1000

    fun connected(account: String): Boolean =
        synchronized(sessions) { (sessions[account]?.expires ?: 0) > now() + 30 }

    fun endSession(account: String) {
        synchronized(sessions) { sessions.remove(account) }
    }

    suspend fun disconnect(account: String) = authLock.withLock {
        endSession(account)
        withContext(Dispatchers.IO) { storage.delete(scope(account)) }
    }

    suspend fun connect(account: String): ConsultantChatGptConnection = authLock.withLock {
        if (account.isBlank()) return@withLock ConsultantChatGptConnection(false, "Inicia sesión en Basadrito primero.")
        try {
            withContext(Dispatchers.IO) {
                val old = storage.read(scope(account))?.let(::JSONObject)
                val priorClient = old?.getString("clientId")
                val priorSubject = old?.getString("subject")
                val hostScope = "chatgpt-device-host"
                val host = storage.read(hostScope)?.takeIf { it.startsWith("urn:uuid:") }
                    ?: "urn:uuid:${UUID.randomUUID()}".also { storage.write(hostScope, it) }
                val state = random()
                val nonce = random()
                val verifier = random()
                val grant = ServerSocket().use { socket ->
                    socket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 2)
                    socket.soTimeout = 800
                    val redirect = "http://127.0.0.1:${socket.localPort}${ChatGptOAuthProtocol.CALLBACK_PATH}"
                    val url = ChatGptOAuthProtocol.authorizeUrl(priorClient, host, redirect, state, nonce, verifier, requestConsent = old?.optBoolean("planDisabled") == true)
                    withContext(Dispatchers.Main) {
                        val customTab = Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }
                        app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtras(customTab)
                        })
                    }
                    val callback = awaitCallback(socket, state, priorClient)
                    if (callback is Callback.Approved) callback to redirect else null
                } ?: return@withContext ConsultantChatGptConnection(false, "No se completó la autorización de ChatGPT.")
                val (approval, redirect) = grant
                val tokenInfo = json(
                    ChatGptOAuthProtocol.TOKEN,
                    form = ChatGptOAuthProtocol.form(mapOf(
                        "grant_type" to "authorization_code",
                        "client_id" to approval.clientId,
                        "code" to approval.code,
                        "code_verifier" to verifier,
                        "redirect_uri" to redirect,
                        "resource" to ChatGptOAuthProtocol.RESOURCE,
                    )),
                )
                val jwks = json(ChatGptOAuthProtocol.JWKS)
                val subject = ChatGptOAuthProtocol.verifiedSubject(tokenInfo.getString("id_token"), jwks, approval.clientId, nonce, now(), priorSubject)
                val permitted = ChatGptOAuthProtocol.permitsPlanUse(tokenInfo.optString("scope"))
                currentCoroutineContext().ensureActive()
                // Keep only verified registration identity; the OAuth tokens never reach disk.
                storage.write(scope(account), JSONObject()
                    .put("clientId", approval.clientId).put("subject", subject)
                    .put("planDisabled", !permitted).toString())
                if (!permitted) {
                    return@withContext ConsultantChatGptConnection(false, "La cuenta no autorizó el uso del plan de ChatGPT. Revisa su elegibilidad o sigue en modo básico.")
                }
                require(tokenInfo.getString("token_type").equals("Bearer", true))
                val bearer = tokenInfo.getString("access_token").also { require(it.isNotBlank() && it.length <= 32768) }
                val lifetime = tokenInfo.getLong("expires_in").also { require(it in 30..86400) }
                val model = chooseModel(json("${ChatGptOAuthProtocol.RESOURCE}/models", bearer = bearer))
                    ?: return@withContext ConsultantChatGptConnection(false, "Tu cuenta no ofreció un modelo disponible para el Consultor.")
                currentCoroutineContext().ensureActive()
                synchronized(sessions) { sessions[account] = Session(bearer, now() + lifetime, model) }
                ConsultantChatGptConnection(true, "Conectado. Las consultas que autorices usarán tu plan de ChatGPT.")
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: HttpFailure) {
            ConsultantChatGptConnection(false, when (error.status) {
                401, 403 -> "OpenAI no autorizó esta conexión. Revisa tu cuenta y tu plan."
                429 -> "ChatGPT alcanzó un límite. Inténtalo más tarde."
                else -> "No se pudo verificar la autorización de ChatGPT."
            })
        } catch (_: Exception) {
            ConsultantChatGptConnection(false, "No se pudo completar la conexión. Reintenta en el navegador del sistema.")
        }
    }

    private suspend fun awaitCallback(socket: ServerSocket, state: String, priorClient: String?): Callback {
        val deadline = android.os.SystemClock.elapsedRealtime() + 180_000
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            currentCoroutineContext().ensureActive()
            val accepted = try { socket.accept() } catch (_: SocketTimeoutException) { continue }
            val result = try {
                accepted.use { client ->
                    client.soTimeout = 1000
                    callbackRequest(client, socket.localPort, state, priorClient)
                }
            } catch (_: IOException) {
                null
            }
            if (result != null) return result
        }
        return Callback.Denied
    }

    private fun callbackRequest(client: Socket, port: Int, state: String, priorClient: String?): Callback? {
        val reader = InputStreamReader(client.getInputStream(), Charsets.US_ASCII).buffered()
        val line = ChatGptOAuthProtocol.readLine(reader, 8192)?.split(' ') ?: return null
        if (line.size != 3 || line[0] != "GET" || line[2] !in setOf("HTTP/1.0", "HTTP/1.1")) return null
        var host: String? = null
        var ended = false
        repeat(32) {
            if (!ended) {
                val header = ChatGptOAuthProtocol.readLine(reader, 2048) ?: return null
                if (header.isEmpty()) ended = true
                else if (header.substringBefore(':').equals("Host", true)) {
                    if (host != null) return null
                    host = header.substringAfter(':').trim()
                }
            }
        }
        val result = if (ended && host == "127.0.0.1:$port") ChatGptOAuthProtocol.callback(line[1], state, priorClient) else null
        val status = if (result == null) "400 Bad Request" else "200 OK"
        val text = if (result == null) "Solicitud no válida." else "Puedes cerrar esta pestaña y volver a Basadrito para ver el resultado."
        val body = text.toByteArray(Charsets.UTF_8)
        client.getOutputStream().use { out ->
            out.write(("HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\n" +
                "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
                "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
            out.write(body)
        }
        return result
    }

    suspend fun ask(account: String, question: String): String = withContext(Dispatchers.IO) {
        val session = synchronized(sessions) { sessions[account] }
        if (session == null || session.expires <= now() + 30) return@withContext "Vuelve a conectar ChatGPT para continuar."
        if (session.paused) return@withContext "El uso de ChatGPT está pausado. Revisa tus límites en el selector de modos antes de reconectar."
        val input = JSONArray().put(JSONObject().put("role", "user").put("content", question))
        val body = JSONObject().put("model", session.model).put("input", input).put("store", false).put("stream", true)
        val connection = connection("${ChatGptOAuthProtocol.RESOURCE}/responses", session.token)
        try {
            write(connection, "application/json", body.toString())
            when (connection.responseCode) {
                200 -> {
                    val coroutine = currentCoroutineContext()
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                        ChatGptOAuthProtocol.completedText(it) { coroutine.ensureActive() }
                    }
                }
                401, 403 -> {
                    synchronized(sessions) { if (sessions[account] === session) sessions.remove(account) }
                    "Se perdió el permiso de ChatGPT. Vuelve a conectar tu cuenta."
                }
                429 -> {
                    session.paused = true
                    "Alcanzaste un límite de ChatGPT. Revisa tu uso desde el selector de modos."
                }
                else -> "ChatGPT no pudo responder ahora. Puedes seguir en modo básico."
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            "ChatGPT no completó la respuesta. Revisa tu conexión o usa el modo básico."
        } finally { connection.disconnect() }
    }

    private fun chooseModel(catalog: JSONObject): String? {
        val models = catalog.optJSONArray("models") ?: return null
        val choices = (0 until models.length()).mapNotNull(models::optJSONObject)
            .filter { it.optString("visibility") == "list" }
            .map { it.optString("slug") }
            .filter { it.matches(Regex("[A-Za-z0-9._-]{1,80}")) }
        return choices.firstOrNull { it.endsWith("-sol") } ?: choices.firstOrNull()
    }

    private class HttpFailure(val status: Int) : IOException()

    private fun connection(url: String, bearer: String?): HttpsURLConnection =
        (URL(url).openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("Cache-Control", "no-store")
            if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
        }

    private fun write(client: HttpsURLConnection, type: String, text: String) {
        client.requestMethod = "POST"
        client.doOutput = true
        client.setRequestProperty("Content-Type", "$type; charset=utf-8")
        val body = text.toByteArray(Charsets.UTF_8)
        try {
            client.setFixedLengthStreamingMode(body.size)
            client.outputStream.use { it.write(body) }
        } finally { body.fill(0) }
    }

    private fun json(url: String, form: String? = null, bearer: String? = null): JSONObject {
        val client = connection(url, bearer)
        try {
            if (form != null) write(client, "application/x-www-form-urlencoded", form)
            val status = client.responseCode
            if (status != 200) throw HttpFailure(status)
            return client.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(4096)
                val text = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(text.length + count < 1048576)
                    text.append(buffer, 0, count)
                }
                JSONObject(text.toString())
            }
        } finally { client.disconnect() }
    }
}
