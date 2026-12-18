package org.basadrito.app

import android.content.Context
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.basadrito.app.feature.tools.CONSULTANT_INSTRUCTIONS
import org.basadrito.app.feature.tools.ConsultantModePlatform
import org.basadrito.app.feature.tools.ConsultantToolSpec
import org.basadrito.app.feature.tools.ConsultantTurn
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class AndroidConsultantModes(context: Context) : ConsultantModePlatform {
    private val router = AndroidOpenRouter(context.applicationContext)
    override val supportsRouter = true
    override suspend fun routerConnected(scope: String) = router.connected(scope)
    override suspend fun connectRouter(scope: String) = router.connect(scope)
    override suspend fun disconnectRouter(scope: String) = router.disconnect(scope)
    override suspend fun askRouter(scope: String, question: String, model: String) = router.ask(scope, question, model)
    override suspend fun routerModels() = router.models()
    override suspend fun askRouterTools(
        scope: String, question: String, model: String,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
        report: (String) -> Unit,
    ) = router.askWithTools(scope, question, model, tools, resolve, report)
    override suspend fun askRouterConversation(
        scope: String, question: String, history: List<ConsultantTurn>, model: String,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
        report: (String) -> Unit,
    ) = router.askWithTools(scope, question, model, tools, resolve, report, history)
    private val chatGpt = AndroidChatGptPlan(context)
    override suspend fun restoreChatGpt(scope: String) = chatGpt.restore(scope)
    override val supportsChatGpt = true
    override fun hasChatGptSession(scope: String) = chatGpt.connected(scope)
    override suspend fun connectChatGpt(scope: String) = chatGpt.connect(scope)
    override suspend fun disconnectChatGpt(scope: String) = chatGpt.disconnect(scope)
    override fun endChatGptSession(scope: String) = chatGpt.endSession(scope)
    override suspend fun askChatGpt(scope: String, question: String) = chatGpt.ask(scope, question)
    override suspend fun askChatGptTools(
        scope: String, question: String,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
    ) = chatGpt.askWithTools(scope, question, tools, resolve)
    override suspend fun askChatGptConversation(
        scope: String, question: String, history: List<ConsultantTurn>,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
    ) = chatGpt.askWithTools(scope, question, tools, resolve, history)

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

    override suspend fun askGemini(apiKey: String, question: String): String =
        askGeminiInternal(apiKey, question, emptyList(), emptyList()) { null }

    override suspend fun askGeminiTools(
        apiKey: String, question: String,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
    ): String = askGeminiInternal(apiKey, question, emptyList(), tools, resolve)

    override suspend fun askGeminiConversation(
        apiKey: String, question: String, history: List<ConsultantTurn>,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
    ): String = askGeminiInternal(apiKey, question, history, tools, resolve)

    private suspend fun askGeminiInternal(
        apiKey: String, question: String, history: List<ConsultantTurn>,
        tools: List<ConsultantToolSpec>, resolve: suspend (String) -> String?,
    ): String = withContext(Dispatchers.IO) {
        try {
            val contents = JSONArray()
            history.forEach { turn ->
                contents.put(
                    JSONObject()
                        .put("role", if (turn.fromUser) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                )
            }
            contents.put(
                JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", question)))
            )
            val declarations = JSONArray()
            tools.forEach { tool ->
                declarations.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put("parameters", JSONObject().put("type", "OBJECT").put("properties", JSONObject()))
                )
            }
            var answer: String? = null
            var round = 0
            while (round < 4 && answer == null) {
                round++
                val body = JSONObject()
                    .put(
                        "systemInstruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    CONSULTANT_INSTRUCTIONS +
                                        " Puedes pedir datos académicos con las funciones disponibles; no inventes datos.",
                                )
                            )
                        ),
                    )
                    .put("contents", contents)
                    .put("generationConfig", JSONObject().put("maxOutputTokens", 900))
                if (tools.isNotEmpty()) {
                    body.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
                }
                val (code, text) = geminiGenerate(apiKey, body)
                when (code) {
                    200 -> {
                        val content = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")
                        val parts = content?.optJSONArray("parts")
                        if (parts == null) {
                            answer = "Gemini no devolvió una respuesta. Intenta con otra pregunta."
                            break
                        }
                        val calls = (0 until parts.length()).mapNotNull {
                            parts.optJSONObject(it)?.optJSONObject("functionCall")
                        }
                        if (calls.isEmpty()) {
                            answer = (0 until parts.length()).mapNotNull { index ->
                                parts.optJSONObject(index)?.takeUnless { it.optBoolean("thought") }
                                    ?.optString("text")?.takeIf { it.isNotBlank() }
                            }.joinToString("\n").ifBlank { "Gemini no devolvió una respuesta en texto." }
                            break
                        }
                        contents.put(JSONObject().put("role", "model").put("parts", parts))
                        val responses = JSONArray()
                        calls.forEach { call ->
                            val name = call.optString("name")
                            val data = resolve(name) ?: "No hay datos disponibles para esa función."
                            responses.put(
                                JSONObject().put(
                                    "functionResponse",
                                    JSONObject().put("name", name)
                                        .put("response", JSONObject().put("result", data)),
                                )
                            )
                        }
                        contents.put(JSONObject().put("role", "user").put("parts", responses))
                    }
                    400, 401, 403 -> {
                        answer = "Gemini rechazó la solicitud. Revisa la clave y los permisos en Google AI Studio."
                        break
                    }
                    429 -> {
                        answer = "Tu proyecto Gemini alcanzó su límite. Revisa la cuota o inténtalo más tarde."
                        break
                    }
                    else -> {
                        answer = "Gemini no está disponible ahora. Puedes volver al modo básico."
                        break
                    }
                }
            }
            answer ?: "Gemini no terminó la consulta. Intenta de nuevo."
        } catch (error: CancellationException) {
            throw error
        } catch (_: IOException) {
            "No pude conectar con Gemini. Comprueba tu conexión o vuelve al modo básico."
        } catch (_: JSONException) {
            "No pude interpretar la respuesta de Gemini."
        }
    }
}
