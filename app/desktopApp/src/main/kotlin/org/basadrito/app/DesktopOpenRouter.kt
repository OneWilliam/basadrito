package org.basadrito.app

import java.net.URI
import java.net.URLDecoder
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.basadrito.app.feature.tools.CONSULTANT_INSTRUCTIONS
import org.basadrito.app.feature.tools.ConsultantToolSpec
import org.basadrito.app.feature.tools.ConsultantChatGptConnection
import org.json.JSONArray
import org.json.JSONObject

internal class DesktopOpenRouter {
    private val storage = DesktopConsultantStore()
    private val lock = Mutex()
    private val random = SecureRandom()
    private fun secret() = ChatGptOAuthProtocol.encode(ByteArray(32).also(random::nextBytes))
    private fun id(account: String) = "router-key:$account"

    suspend fun connected(account: String) = account.isNotBlank() && !storage.read(id(account)).isNullOrBlank()

    suspend fun disconnect(account: String) = lock.withLock {
        withContext(Dispatchers.IO) { storage.delete(id(account)) }
    }

    suspend fun connect(account: String) = lock.withLock {
        withContext(Dispatchers.IO) {
            try {
                require(account.isNotBlank())
                val verifier = secret()
                val path = "/oauth/" + secret()
                val code = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { socket ->
                    socket.soTimeout = 800
                    val params = ChatGptOAuthProtocol.form(mapOf(
                        "callback_url" to "http://127.0.0.1:${socket.localPort}$path",
                        "code_challenge" to ChatGptOAuthProtocol.challenge(verifier),
                        "code_challenge_method" to "S256",
                    ))
                    openSystemBrowser("https://openrouter.ai/auth?$params")
                    awaitCallback(socket) { target ->
                        val uri = runCatching { URI(target) }.getOrNull()
                        if (uri == null) null
                        else if (uri.rawPath != path || uri.isAbsolute || uri.rawAuthority != null || uri.rawFragment != null) null
                        else {
                            val params = (uri.rawQuery ?: "").split('&').filter { it.isNotEmpty() }.mapNotNull { part ->
                                val idx = part.indexOf('=')
                                if (idx < 0) null
                                else URLDecoder.decode(part.substring(0, idx), "UTF-8") to URLDecoder.decode(part.substring(idx + 1), "UTF-8")
                            }
                            if (params.any { it.first == "error" }) ""
                            else params.filter { it.first == "code" }.map { it.second }.singleOrNull()
                        }
                    }
                }
                require(!code.isNullOrBlank())
                val key = post("auth/keys", JSONObject().put("code", code)
                    .put("code_verifier", verifier).put("code_challenge_method", "S256")).getString("key")
                require(key.startsWith("sk-or-") && key.length in 20..512)
                currentCoroutineContext().ensureActive()
                storage.write(id(account), key)
                ConsultantChatGptConnection(true, "OpenRouter conectado")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ConsultantChatGptConnection(false, "No se completó la autorización de OpenRouter. Vuelve a intentarlo.")
            }
        }
    }

    suspend fun ask(account: String, question: String, model: String) = withContext(Dispatchers.IO) {
        try {
            val key = storage.read(id(account)) ?: return@withContext "Vuelve a conectar OpenRouter."
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", CONSULTANT_INSTRUCTIONS))
                .put(JSONObject().put("role", "user").put("content", question))
            val response = post("chat/completions", JSONObject().put("messages", messages)
                .put("model", model).put("max_tokens", 900), key)
            val message = response.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val content = message.optString("content").takeUnless { it.isBlank() || it == "null" }
            val reasoning = message.optString("reasoning").takeUnless { it.isBlank() || it == "null" }
            (content ?: reasoning)?.trim()?.takeIf { it.isNotBlank() } ?: "El modelo no devolvió texto."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Status) {
            when (e.code) {
                401 -> {
                    disconnect(account)
                    "La clave caducó. Reconecta OpenRouter."
                }
                402 -> "Crédito insuficiente. Elige un modelo gratuito."
                429 -> "Límite de OpenRouter alcanzado. Espera o usa el modo básico."
                else -> "Este modelo no está disponible. Revisa el selector de OpenRouter."
            }
        } catch (_: Exception) {
            "No se pudo consultar OpenRouter. Revisa tu conexión."
        }
    }

    suspend fun askWithTools(
        account: String,
        question: String,
        model: String,
        tools: List<ConsultantToolSpec>,
        resolve: suspend (String) -> String?,
    ) = withContext(Dispatchers.IO) {
        try {
            val key = storage.read(id(account)) ?: return@withContext "Vuelve a conectar OpenRouter."
            val messages = JSONArray()
                .put(
                    JSONObject().put("role", "system").put(
                        "content",
                        CONSULTANT_INSTRUCTIONS + " Puedes pedir datos académicos con las funciones disponibles; no inventes datos.",
                    )
                )
                .put(JSONObject().put("role", "user").put("content", question))
            val definitions = JSONArray()
            tools.forEach { tool ->
                definitions.put(
                    JSONObject()
                        .put("type", "function")
                        .put(
                            "function",
                            JSONObject()
                                .put("name", tool.name)
                                .put("description", tool.description)
                                .put(
                                    "parameters",
                                    JSONObject()
                                        .put("type", "object")
                                        .put("properties", JSONObject())
                                        .put("additionalProperties", false),
                                ),
                        )
                )
            }
            var answer: String? = null
            var round = 0
            while (round < 4 && answer == null) {
                round++
                val response = post(
                    "chat/completions",
                    JSONObject()
                        .put("messages", messages)
                        .put("model", model)
                        .put("max_tokens", 900)
                        .put("tools", definitions)
                        .put("tool_choice", "auto"),
                    key,
                )
                val message = response.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                val calls = message.optJSONArray("tool_calls")
                if (calls == null || calls.length() == 0) {
                    val content = message.optString("content").takeUnless { it.isBlank() || it == "null" }
                    val reasoning = message.optString("reasoning").takeUnless { it.isBlank() || it == "null" }
                    answer = (content ?: reasoning)?.trim()?.takeIf { it.isNotBlank() } ?: "El modelo no devolvió texto."
                    break
                }
                messages.put(message)
                for (i in 0 until calls.length()) {
                    val call = calls.getJSONObject(i)
                    val name = call.optJSONObject("function")?.optString("name").orEmpty()
                    val data = resolve(name) ?: "No hay datos disponibles para esa función."
                    messages.put(
                        JSONObject()
                            .put("role", "tool")
                            .put("tool_call_id", call.optString("id"))
                            .put("content", data),
                    )
                }
            }
            answer ?: "El modelo no terminó la consulta. Intenta de nuevo."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Status) {
            when (e.code) {
                401 -> {
                    disconnect(account)
                    "La clave caducó. Reconecta OpenRouter."
                }
                402 -> "Crédito insuficiente. Elige un modelo gratuito."
                429 -> "Límite de OpenRouter alcanzado. Espera o usa el modo básico."
                else -> "Este modelo no está disponible o no admite consultas. Revisa el selector de OpenRouter."
            }
        } catch (_: Exception) {
            "No se pudo consultar OpenRouter. Revisa tu conexión."
        }
    }

    private class Status(val code: Int, val body: String = "") : Exception("HTTP $code: $body")

    private fun post(endpoint: String, body: JSONObject, key: String? = null): JSONObject {
        val conn = URL("https://openrouter.ai/api/v1/$endpoint").openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000
            conn.readTimeout = 45000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("X-Title", "Basadrito")
            if (key != null) conn.setRequestProperty("Authorization", "Bearer $key")
            conn.outputStream.use { it.write(body.toString().encodeToByteArray()) }
            if (conn.responseCode != 200) {
                val detail = runCatching {
                    conn.errorStream?.bufferedReader()?.use { it.readText().take(400) }
                }.getOrNull().orEmpty()
                throw Status(conn.responseCode, detail)
            }
            return conn.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(4096)
                val text = StringBuilder()
                while (true) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    require(text.length + n < 1048576)
                    text.append(buffer, 0, n)
                }
                JSONObject(text.toString())
            }
        } finally {
            conn.disconnect()
        }
    }
}
