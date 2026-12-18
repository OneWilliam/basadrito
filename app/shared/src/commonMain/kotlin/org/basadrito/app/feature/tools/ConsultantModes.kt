package org.basadrito.app.feature.tools

import androidx.compose.runtime.*

data class ConsultantChatGptConnection(val ready: Boolean, val message: String)

interface ConsultantModePlatform {
    fun readMode(scope: String): String?
    fun writeMode(scope: String, mode: String)
    suspend fun askGemini(apiKey: String, question: String): String
    val supportsChatGpt: Boolean get() = false
    fun hasChatGptSession(scope: String): Boolean = false
    suspend fun connectChatGpt(scope: String) = ConsultantChatGptConnection(false, "No disponible en esta plataforma.")
    suspend fun disconnectChatGpt(scope: String) {}
    fun endChatGptSession(scope: String) {}
    suspend fun askChatGpt(scope: String, question: String): String = "ChatGPT no está conectado."
}

val LocalConsultantModePlatform = staticCompositionLocalOf<ConsultantModePlatform?> { null }
internal enum class ConsultantMode { BASIC, BYOK, CHATGPT }
internal class AuthorizedConsultantQuestion internal constructor(val question: String, val mode: ConsultantMode, private val generation: Int) {
    private var used = false

    fun consume(current: Int): Boolean {
        if (used || generation != current) return false
        used = true
        return true
    }
}

internal fun consultantQuestionWarning(question: String): String? = when {
    question.length > 1200 -> "La consulta externa admite hasta 1200 caracteres."
    Regex("(?i)[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9.-]+\\.[a-z]{2,}").containsMatchIn(question) ||
        Regex("\\b(?:[0-9]{8,}|[0-9]{4}-[0-9]{6})\\b").containsMatchIn(question) ||
        Regex("(?i)\\b(?:AIza[A-Za-z0-9_-]{20,}|sk-[A-Za-z0-9_-]{16,})\\b").containsMatchIn(question) ->
        "Quita correos, identificadores o claves antes de enviar. Si es personal, usa el modo básico."
    else -> null
}

internal class ConsultantModes(private val platform: ConsultantModePlatform?, private val scope: String) {
    private var key by mutableStateOf("")
    private var generation = 0
    var mode by mutableStateOf(ConsultantMode.entries.firstOrNull { it.name == platform?.readMode(scope) })
        private set
    var pending by mutableStateOf<String?>(null)
        private set
    val supportsByok get() = platform != null
    val supportsChatGpt get() = platform?.supportsChatGpt == true
    val ready get() = when (mode) {
        ConsultantMode.BYOK -> key.isNotEmpty()
        ConsultantMode.CHATGPT -> platform?.hasChatGptSession(scope) == true
        else -> false
    }
    val providerLabel get() = if (mode == ConsultantMode.CHATGPT) "ChatGPT" else "Gemini"
    val modeLabel get() = when (mode) {
        ConsultantMode.CHATGPT -> "ChatGPT"
        ConsultantMode.BYOK -> "BYOK"
        else -> "Modo básico"
    }

    suspend fun connectChatGpt(): ConsultantChatGptConnection {
        val result = platform?.connectChatGpt(scope)
            ?: return ConsultantChatGptConnection(false, "No disponible en esta plataforma.")
        if (result.ready) choose(ConsultantMode.CHATGPT, "")
        return result
    }

    suspend fun disconnectChatGpt() {
        platform?.disconnectChatGpt(scope)
        if (mode == ConsultantMode.CHATGPT) chooseBasic()
    }

    fun endScreenSession() {
        generation++
        pending = null
        key = ""
        platform?.endChatGptSession(scope)
    }

    fun chooseBasic() = choose(ConsultantMode.BASIC, "")

    fun chooseByok(input: String): Boolean {
        val value = input.trim()
        if (!supportsByok || !Regex("[A-Za-z0-9_-]{20,256}").matches(value)) return false
        choose(ConsultantMode.BYOK, value)
        return true
    }

    private fun choose(value: ConsultantMode, newKey: String) {
        if (value != ConsultantMode.CHATGPT) platform?.endChatGptSession(scope)
        generation++
        key = newKey
        pending = null
        mode = value
        platform?.writeMode(scope, value.name)
    }

    fun confirm(question: String) {
        if (ready && question.isNotBlank()) pending = question
    }

    fun dismissConfirmation() { pending = null }

    fun authorize(): AuthorizedConsultantQuestion? {
        val question = pending ?: return null
        pending = null
        return if (ready && consultantQuestionWarning(question) == null) {
            AuthorizedConsultantQuestion(question, checkNotNull(mode), generation)
        } else null
    }

    suspend fun askExternal(approved: AuthorizedConsultantQuestion): String {
        val adapter = platform
        if (!ready || adapter == null || mode != approved.mode || !approved.consume(generation)) {
            return "No se envió la consulta. Conecta el proveedor y confirma de nuevo."
        }
        consultantQuestionWarning(approved.question)?.let { return it }
        return when (approved.mode) {
            ConsultantMode.CHATGPT -> adapter.askChatGpt(scope, approved.question)
            ConsultantMode.BYOK -> adapter.askGemini(key, approved.question)
            ConsultantMode.BASIC -> "No se envió la consulta."
        }
    }
}

@Composable
internal fun rememberConsultantModes(scope: String): ConsultantModes {
    val platform = LocalConsultantModePlatform.current
    return remember(scope, platform) { ConsultantModes(platform, scope) }
}
