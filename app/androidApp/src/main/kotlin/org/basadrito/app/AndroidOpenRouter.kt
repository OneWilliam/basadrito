package org.basadrito.app

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import org.basadrito.app.feature.tools.ConsultantChatGptConnection
import org.json.JSONArray
import org.json.JSONObject

internal class AndroidOpenRouter(private val app: Context) {
    private val storage = AndroidConsultantHistory(app)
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
                    withContext(Dispatchers.Main) {
                        app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://openrouter.ai/auth?$params"))
                            .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    awaitCallback(socket) { target ->
                        val uri = Uri.parse(target)
                        if (uri.encodedPath != path || uri.isAbsolute || uri.authority != null || uri.fragment != null) null
                        else if (uri.getQueryParameter("error") != null) ""
                        else uri.getQueryParameters("code").singleOrNull()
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
            response.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                .getString("content").trim().ifBlank { "El modelo no devolvió texto." }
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

    private class Status(val code: Int) : Exception()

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
            if (conn.responseCode != 200) throw Status(conn.responseCode)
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
