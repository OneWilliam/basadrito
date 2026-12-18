package org.basadrito.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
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
import org.basadrito.app.feature.tools.CONSULTANT_INSTRUCTIONS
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
        @Volatile var retryAt = 0L
    }

    private fun <T> retryIo(times: Int = 6, block: () -> T): T {
        var last: java.io.IOException? = null
        for (attempt in 0 until times) {
            try {
                return block()
            } catch (error: java.net.UnknownHostException) {
                last = error
                if (attempt < times - 1) Thread.sleep(1_000L * (attempt + 1))
            }
        }
        throw last!!
    }

    private fun random() = ChatGptOAuthProtocol.encode(ByteArray(32).also(secure::nextBytes))
    private fun scope(account: String) = "chatgpt-registration:$account"
    private fun now() = System.currentTimeMillis() / 1000

    fun connected(account: String): Boolean =
        synchronized(sessions) { sessions.containsKey(account) }

    fun endSession(account: String) {
        synchronized(sessions) { sessions.remove(account) }
    }

    suspend fun restore(account: String) = authLock.withLock {
        if (account.isBlank()) return@withLock
        val info = storage.read(scope(account))?.let(::JSONObject) ?: return@withLock
        if (info.has("access") && (info.has("refresh") || info.getLong("expires") > now() + 30)) {
            synchronized(sessions) {
                sessions[account] = Session(info.getString("access"), info.getLong("expires"), info.getString("model"))
            }
        }
    }

    private suspend fun saveSession(account: String, info: JSONObject, tokens: JSONObject, model: String): Session {
        require(tokens.getString("token_type").equals("Bearer", true))
        val access = tokens.getString("access_token").also { require(it.length in 1..32768) }
        val expiry = now() + tokens.getLong("expires_in").also { require(it in 30..86400) }
        info.put("access", access).put("expires", expiry).put("model", model)
        tokens.optString("refresh_token").takeIf { it.isNotBlank() }?.let { info.put("refresh", it) }
        storage.write(scope(account), info.toString())
        return Session(access, expiry, model).also { synchronized(sessions) { sessions[account] = it } }
    }

    private suspend fun activeSession(account: String): Session? = authLock.withLock {
        val session = synchronized(sessions) { sessions[account] } ?: return@withLock null
        if (session.expires > now() + 30) return@withLock session
        val info = storage.read(scope(account))?.let(::JSONObject) ?: return@withLock null
        if (info.has("refresh")) {
            try {
                val tokens = json(ChatGptOAuthProtocol.TOKEN, form = ChatGptOAuthProtocol.form(mapOf(
                    "grant_type" to "refresh_token", "client_id" to info.getString("clientId"),
                    "resource" to ChatGptOAuthProtocol.RESOURCE, "refresh_token" to info.getString("refresh"),
                )))
                if (!tokens.has("scope") || ChatGptOAuthProtocol.permitsPlanUse(tokens.getString("scope"))) {
                    return@withLock saveSession(account, info, tokens, session.model)
                }
            } catch (e: HttpFailure) {
                if (e.status !in listOf(400, 401, 403)) throw e
            }
        }
        clearTokens(account, info)
        null
    }

    private suspend fun clearTokens(account: String, info: JSONObject) {
        endSession(account)
        listOf("access", "refresh", "expires", "model").forEach { info.remove(it) }
        storage.write(scope(account), info.toString())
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
                class Grant(
                    val approval: Callback.Approved,
                    val redirect: String,
                    val verifier: String,
                    val nonce: String,
                )
                class AuthorizationDenied : Exception()
                suspend fun authorize(clientId: String?, requestConsent: Boolean): Grant? {
                    val state = random()
                    val nonce = random()
                    val verifier = random()
                    return ServerSocket().use { socket ->
                        socket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 2)
                        socket.soTimeout = 800
                        val redirect = "http://127.0.0.1:${socket.localPort}${ChatGptOAuthProtocol.CALLBACK_PATH}"
                        val url = ChatGptOAuthProtocol.authorizeUrl(clientId, host, redirect, state, nonce, verifier, requestConsent = requestConsent)
                        withContext(Dispatchers.Main) { openAuthTab(app, url) }
                        val callback = awaitCallback(socket) { ChatGptOAuthProtocol.callback(it, state, clientId) }
                        when (callback) {
                            is Callback.Approved -> Grant(callback, redirect, verifier, nonce)
                            is Callback.Denied -> throw AuthorizationDenied()
                            else -> null
                        }
                    }
                }
                fun exchange(grant: Grant): JSONObject =
                    json(
                        ChatGptOAuthProtocol.TOKEN,
                        form = ChatGptOAuthProtocol.form(mapOf(
                            "grant_type" to "authorization_code",
                            "client_id" to grant.approval.clientId,
                            "code" to grant.approval.code,
                            "code_verifier" to grant.verifier,
                            "redirect_uri" to grant.redirect,
                            "resource" to ChatGptOAuthProtocol.RESOURCE,
                        )),
                    )
                // Registro nuevo: el primer canje con el client_id emitido devuelve invalid_grant.
                // La especificación pide descartar el código y repetir la autorización una vez
                // con ese client_id (sin agent_name_hint).
                val denyMessage = "OpenAI no permitió autorizar esta conexión. Si tu cuenta no tiene un plan de ChatGPT compatible, usa OpenRouter o Gemini."
                var grant = try {
                    authorize(priorClient, old?.optBoolean("planDisabled") == true)
                } catch (_: AuthorizationDenied) {
                    return@withContext ConsultantChatGptConnection(false, denyMessage)
                } ?: return@withContext ConsultantChatGptConnection(false, "No se completó la autorización de ChatGPT.")
                val tokenInfo = try {
                    exchange(grant)
                } catch (error: HttpFailure) {
                    if (error.status == 400 && error.body.contains("invalid_grant") && priorClient == null) {
                        android.util.Log.i("ConsultorOAuth", "invalid_grant en registro nuevo; reintento con ${grant.approval.clientId}")
                        grant = try {
                            authorize(grant.approval.clientId, false)
                        } catch (_: AuthorizationDenied) {
                            return@withContext ConsultantChatGptConnection(false, denyMessage)
                        } ?: return@withContext ConsultantChatGptConnection(false, "No se completó la autorización de ChatGPT.")
                        exchange(grant)
                    } else throw error
                }
                val approval = grant.approval
                val redirect = grant.redirect
                val nonce = grant.nonce
                val jwks = json(ChatGptOAuthProtocol.JWKS)
                val subject = ChatGptOAuthProtocol.verifiedSubject(tokenInfo.getString("id_token"), jwks, approval.clientId, nonce, now(), priorSubject)
                val permitted = ChatGptOAuthProtocol.permitsPlanUse(tokenInfo.optString("scope"))
                currentCoroutineContext().ensureActive()
                val info = JSONObject().put("clientId", approval.clientId).put("subject", subject)
                    .put("planDisabled", !permitted)
                endSession(account)
                storage.write(scope(account), info.toString())
                if (!permitted) {
                    return@withContext ConsultantChatGptConnection(false, "La cuenta no autorizó el uso del plan de ChatGPT. Revisa su elegibilidad o sigue en modo básico.")
                }
                require(tokenInfo.getString("token_type").equals("Bearer", true))
                val bearer = tokenInfo.getString("access_token").also { require(it.isNotBlank() && it.length <= 32768) }
                val model = chooseModel(json("${ChatGptOAuthProtocol.RESOURCE}/models", bearer = bearer))
                    ?: return@withContext ConsultantChatGptConnection(false, "Tu cuenta no ofreció un modelo disponible para el Consultor.")
                currentCoroutineContext().ensureActive()
                saveSession(account, info, tokenInfo, model)
                ConsultantChatGptConnection(true, "Conectado. Las consultas que autorices usarán tu plan de ChatGPT.")
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: HttpFailure) {
            android.util.Log.w("ConsultorOAuth", "ChatGPT token HTTP " + error.status + " " + error.body, error)
            ConsultantChatGptConnection(false, when (error.status) {
                401, 403 -> "OpenAI no autorizó esta conexión. Revisa tu cuenta y tu plan."
                429 -> "ChatGPT alcanzó un límite. Inténtalo más tarde."
                else -> "No se pudo verificar la autorización de ChatGPT."
            })
        } catch (error: Exception) {
            android.util.Log.w("ConsultorOAuth", "ChatGPT connect: " + error.javaClass.simpleName + ": " + error.message, error)
            val mensaje =
                if (error is java.net.UnknownHostException)
                    "No se pudo conectar con OpenAI (fallo de DNS o red). Revisa tu conexión y vuelve a intentarlo."
                else "No se pudo completar la conexión. Reintenta en el navegador del sistema."
            ConsultantChatGptConnection(false, mensaje)
        }
    }

    suspend fun ask(account: String, question: String): String = withContext(Dispatchers.IO) {
        val session = try { activeSession(account) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { return@withContext "No se pudo renovar ChatGPT. Reintenta en unos minutos." }
        if (session == null) return@withContext "Vuelve a conectar ChatGPT para continuar."
        if (session.retryAt > now()) return@withContext "El uso de ChatGPT está pausado. Revisa tus límites en el selector de modos antes de reconectar."
        val input = JSONArray().put(JSONObject().put("role", "user").put("content", question))
        val body = JSONObject().put("model", session.model).put("instructions", CONSULTANT_INSTRUCTIONS).put("input", input).put("store", false).put("stream", true)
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
                    authLock.withLock {
                        if (synchronized(sessions) { sessions[account] === session }) {
                            storage.read(scope(account))?.let { clearTokens(account, JSONObject(it)) }
                        }
                    }
                    "Se perdió el permiso de ChatGPT. Vuelve a conectar tu cuenta."
                }
                429 -> {
                    session.retryAt = now() + (connection.getHeaderField("Retry-After")?.toLongOrNull() ?: 60L).coerceIn(1, 86400)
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

    private class HttpFailure(val status: Int, val body: String = "") :
        IOException("HTTP $status: $body")

    private fun connection(url: String, bearer: String?): HttpsURLConnection {
        // El DNS del dispositivo puede fallar un instante al volver del navegador: se reintenta.
        val host = URL(url).host
        retryIo { InetAddress.getByName(host) }
        return (URL(url).openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("Cache-Control", "no-store")
            if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
        }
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
            if (status != 200) {
                val detail = runCatching {
                    client.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(500) }
                }.getOrNull().orEmpty()
                throw HttpFailure(status, detail)
            }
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
