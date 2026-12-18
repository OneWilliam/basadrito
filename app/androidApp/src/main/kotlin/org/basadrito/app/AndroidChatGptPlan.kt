package org.basadrito.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.basadrito.app.ChatGptOAuthProtocol.Callback
import org.basadrito.app.feature.tools.ConsultantChatGptConnection
import org.basadrito.app.feature.tools.ConsultantToolSpec
import org.basadrito.app.feature.tools.ConsultantTurn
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
        val request = jsonRequest(
            "${ChatGptOAuthProtocol.RESOURCE}/responses",
            body.toString(),
            "application/json; charset=utf-8",
            session.token,
        )
        try {
            httpExecute(request).use { response ->
                when (response.code) {
                    200 -> {
                        val coroutine = currentCoroutineContext()
                        response.body!!.byteStream().bufferedReader(Charsets.UTF_8).use {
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
                        session.retryAt = now() + (response.header("Retry-After")?.toLongOrNull() ?: 60L).coerceIn(1, 86400)
                        "Alcanzaste un límite de ChatGPT. Revisa tu uso desde el selector de modos."
                    }
                    else -> "ChatGPT no pudo responder ahora. Puedes seguir en modo básico."
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            "ChatGPT no completó la respuesta. Revisa tu conexión o usa el modo básico."
        }
    }

    suspend fun askWithTools(
        account: String,
        question: String,
        tools: List<ConsultantToolSpec>,
        resolve: suspend (String) -> String?,
        history: List<ConsultantTurn> = emptyList(),
    ): String = withContext(Dispatchers.IO) {
        val session = try { activeSession(account) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { return@withContext "No se pudo renovar ChatGPT. Reintenta en unos minutos." }
        if (session == null) return@withContext "Vuelve a conectar ChatGPT para continuar."
        if (session.retryAt > now()) return@withContext "El uso de ChatGPT está pausado. Revisa tus límites en el selector de modos antes de reconectar."
        try {
            val input = JSONArray()
            history.forEach { turn ->
                input.put(
                    JSONObject()
                        .put("role", if (turn.fromUser) "user" else "assistant")
                        .put("content", turn.text)
                )
            }
            input.put(JSONObject().put("role", "user").put("content", question))
            val definitions = JSONArray()
            tools.forEach { tool ->
                definitions.put(
                    JSONObject()
                        .put("type", "function")
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put(
                            "parameters",
                            JSONObject()
                                .put("type", "object")
                                .put("properties", JSONObject())
                                .put("additionalProperties", false),
                        )
                )
            }
            var answer: String? = null
            var round = 0
            while (round < 4 && answer == null) {
                round++
                val payload = JSONObject()
                    .put("model", session.model)
                    .put(
                        "instructions",
                        CONSULTANT_INSTRUCTIONS +
                            " Puedes pedir datos académicos con las funciones disponibles; no inventes datos.",
                    )
                    .put("input", input)
                    .put("store", false)
                    .put("stream", false)
                if (tools.isNotEmpty()) payload.put("tools", definitions).put("tool_choice", "auto")
                val request = jsonRequest(
                    "${ChatGptOAuthProtocol.RESOURCE}/responses",
                    payload.toString(),
                    "application/json; charset=utf-8",
                    session.token,
                )
                val response = httpExecute(request).use { r ->
                    val code = r.code
                    val text = r.body?.string().orEmpty()
                    if (code == 401 || code == 403) {
                        authLock.withLock {
                            if (synchronized(sessions) { sessions[account] === session }) {
                                storage.read(scope(account))?.let { clearTokens(account, JSONObject(it)) }
                            }
                        }
                        return@withContext "Se perdió el permiso de ChatGPT. Vuelve a conectar tu cuenta."
                    }
                    if (code == 429) {
                        val retry = r.header("Retry-After")?.toLongOrNull() ?: 60L
                        session.retryAt = now() + retry.coerceIn(1, 86400)
                        return@withContext "Alcanzaste un límite de ChatGPT. Revisa tu uso desde el selector de modos."
                    }
                    if (code != 200) return@withContext "ChatGPT no pudo responder ahora. Puedes seguir en modo básico."
                    JSONObject(text)
                }
                val output = response.optJSONArray("output")
                val calls = mutableListOf<JSONObject>()
                val texts = mutableListOf<String>()
                if (output != null) {
                    for (i in 0 until output.length()) {
                        val item = output.optJSONObject(i) ?: continue
                        when (item.optString("type")) {
                            "function_call" -> calls += item
                            "message" -> {
                                val content = item.optJSONArray("content") ?: continue
                                for (j in 0 until content.length()) {
                                    val part = content.optJSONObject(j) ?: continue
                                    val value = part.optString("text").ifBlank { part.optString("refusal") }
                                    if (value.isNotBlank()) texts += value
                                }
                            }
                        }
                    }
                }
                if (calls.isEmpty()) {
                    answer = texts.joinToString("\n").trim().ifBlank {
                        response.optString("output_text").trim().ifBlank { "ChatGPT no devolvió texto." }
                    }
                    break
                }
                if (output != null) {
                    for (i in 0 until output.length()) output.optJSONObject(i)?.let { input.put(it) }
                }
                calls.forEach { call ->
                    val name = call.optString("name")
                    val data = resolve(name) ?: "No hay datos disponibles para esa función."
                    input.put(
                        JSONObject()
                            .put("type", "function_call_output")
                            .put("call_id", call.optString("call_id"))
                            .put("output", data)
                    )
                }
            }
            answer ?: "ChatGPT no terminó la consulta. Intenta de nuevo."
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            "ChatGPT no completó la respuesta. Revisa tu conexión o usa el modo básico."
        }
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

    private fun json(url: String, form: String? = null, bearer: String? = null): JSONObject {
        val request = jsonRequest(url, form, "application/x-www-form-urlencoded; charset=utf-8", bearer)
        httpExecute(request).use { response ->
            val status = response.code
            if (status != 200) {
                val detail = runCatching { response.body?.string()?.take(500) }.getOrNull().orEmpty()
                throw HttpFailure(status, detail)
            }
            return JSONObject(response.bodyTextLimited())
        }
    }
}