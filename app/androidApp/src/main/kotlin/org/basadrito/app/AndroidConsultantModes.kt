package org.basadrito.app

import android.content.Context
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.basadrito.app.feature.tools.ConsultantModePlatform
import org.basadrito.app.feature.tools.ConsultantToolSpec
import org.json.JSONException
import org.json.JSONObject

internal class AndroidConsultantModes(context: Context) : ConsultantModePlatform {
    private val router = AndroidOpenRouter(context.applicationContext)
    override val supportsRouter = true
    override suspend fun routerConnected(scope: String) = router.connected(scope)
    override suspend fun connectRouter(scope: String) = router.connect(scope)
    override suspend fun disconnectRouter(scope: String) = router.disconnect(scope)
    override suspend fun askRouter(scope: String, question: String, model: String) = router.ask(scope, question, model)
    override suspend fun askRouterTools(
        scope: String, question: String, model: String,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
    ) = router.askWithTools(scope, question, model, tools, resolve)
    private val chatGpt = AndroidChatGptPlan(context)
    override suspend fun restoreChatGpt(scope: String) = chatGpt.restore(scope)
    override val supportsChatGpt = true
    override fun hasChatGptSession(scope: String) = chatGpt.connected(scope)
    override suspend fun connectChatGpt(scope: String) = chatGpt.connect(scope)
    override suspend fun disconnectChatGpt(scope: String) = chatGpt.disconnect(scope)
    override fun endChatGptSession(scope: String) = chatGpt.endSession(scope)
    override suspend fun askChatGpt(scope: String, question: String) = chatGpt.ask(scope, question)

    private val prefs =
        runCatching {
            val masterKey =
                androidx.security.crypto.MasterKey.Builder(context.applicationContext)
                    .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
                    .build()
            androidx.security.crypto.EncryptedSharedPreferences.create(
                context.applicationContext,
                "consultant_mode",
                masterKey,
                androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrElse { context.getSharedPreferences("consultant_mode", Context.MODE_PRIVATE) }

    override fun consentAccepted(scope: String): Boolean =
        prefs.getBoolean("consent-" + consultantAccountKey(scope), false)
    override fun acceptConsent(scope: String) {
        prefs.edit().putBoolean("consent-" + consultantAccountKey(scope), true).apply()
    }

    override fun readMode(scope: String): String? = prefs.getString(consultantAccountKey(scope), null)
    override fun writeMode(scope: String, mode: String) {
        prefs.edit().putString(consultantAccountKey(scope), mode).apply()
    }
    suspend fun delete(scope: String) {
        router.disconnect(scope)
        chatGpt.disconnect(scope)
        check(prefs.edit().remove(consultantAccountKey(scope)).commit())
    }

    override suspend fun askGemini(apiKey: String, question: String): String = withContext(Dispatchers.IO) {
        var connection: HttpsURLConnection? = null
        try {
            val client = URL(GEMINI_URL).openConnection() as HttpsURLConnection
            connection = client
            client.instanceFollowRedirects = false
            client.connectTimeout = 10_000
            client.readTimeout = 15_000
            client.requestMethod = "POST"
            client.doOutput = true
            client.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            client.setRequestProperty("x-goog-api-key", apiKey)
            val body = """{"systemInstruction":{"parts":[{"text":${JSONObject.quote(org.basadrito.app.feature.tools.CONSULTANT_INSTRUCTIONS)}}]},"contents":[{"role":"user","parts":[{"text":${JSONObject.quote(question)}}]}],"generationConfig":{"maxOutputTokens":512}}"""
            val payload = body.toByteArray(Charsets.UTF_8)
            client.setFixedLengthStreamingMode(payload.size)
            client.outputStream.use { it.write(payload) }
            when (client.responseCode) {
                200 -> {
                    val response = client.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val buffer = CharArray(2048)
                        buildString {
                            while (true) {
                                val amount = reader.read(buffer)
                                if (amount < 0) break
                                if (length + amount > 64_000) throw IOException("Response too large")
                                append(buffer, 0, amount)
                            }
                        }
                    }
                    val parts = JSONObject(response).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")
                    if (parts == null) {
                        "Gemini no devolvió una respuesta. Intenta con otra pregunta."
                    } else {
                        (0 until parts.length()).mapNotNull { index ->
                            parts.optJSONObject(index)?.takeUnless { it.optBoolean("thought") }
                                ?.optString("text")?.takeIf { it.isNotBlank() }
                        }.joinToString("\n").ifBlank { "Gemini no devolvió una respuesta en texto." }
                    }
                }
                400, 401, 403 -> "Gemini rechazó la solicitud. Revisa la clave y los permisos en Google AI Studio."
                429 -> "Tu proyecto Gemini alcanzó su límite. Revisa la cuota o inténtalo más tarde."
                else -> "Gemini no está disponible ahora. Puedes volver al modo básico."
            }
        } catch (_: IOException) {
            "No pude conectar con Gemini. Comprueba tu conexión o vuelve al modo básico."
        } catch (_: JSONException) {
            "No pude interpretar la respuesta de Gemini."
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent"
    }
}
