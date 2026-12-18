package org.basadrito.app.feature.tools

import androidx.compose.runtime.*

interface ConsultantModePlatform {
    fun readMode(scope: String): String?
    fun writeMode(scope: String, mode: String)
    suspend fun askGemini(apiKey: String, question: String): String
}

val LocalConsultantModePlatform = staticCompositionLocalOf<ConsultantModePlatform?> { null }
internal enum class ConsultantMode { BASIC, BYOK }
internal class AuthorizedConsultantQuestion internal constructor(val question: String, private val generation: Int) {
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
    val ready get() = mode == ConsultantMode.BYOK && key.isNotEmpty()

    fun chooseBasic() = choose(ConsultantMode.BASIC, "")

    fun chooseByok(input: String): Boolean {
        val value = input.trim()
        if (!supportsByok || !Regex("[A-Za-z0-9_-]{20,256}").matches(value)) return false
        choose(ConsultantMode.BYOK, value)
        return true
    }

    private fun choose(value: ConsultantMode, newKey: String) {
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
            AuthorizedConsultantQuestion(question, generation)
        } else null
    }

    suspend fun askExternal(approved: AuthorizedConsultantQuestion): String {
        val adapter = platform
        if (!ready || adapter == null || !approved.consume(generation)) {
            return "No se envió la consulta. Confirma de nuevo con la clave actual."
        }
        consultantQuestionWarning(approved.question)?.let { return it }
        return adapter.askGemini(key, approved.question)
    }
}

@Composable
internal fun rememberConsultantModes(scope: String): ConsultantModes {
    val platform = LocalConsultantModePlatform.current
    return remember(scope, platform) { ConsultantModes(platform, scope) }
}
