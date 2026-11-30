package org.basadrito.app.data.moodle

enum class MoodleLoginStep {
    TOKEN,
    SITE_INFO,
}

class MoodleLoginFailure(val step: MoodleLoginStep, cause: Throwable) :
    IllegalStateException("No se pudo completar el acceso de Moodle en ${step.name}.", cause)

/** HTTP 200 + no token: Moodle explains why with a machine code, never with the password. */
internal class MoodleTokenRejected(
    private val errorCode: String?,
    private val hadMessage: Boolean,
) : IllegalStateException("Moodle rechazó el acceso.") {
    fun safeCode(): String {
        val normalized =
            errorCode
                ?.trim()
                ?.lowercase()
                ?.takeWhile { it.isLetterOrDigit() || it == '_' }
                ?.take(40)
        return when {
            !normalized.isNullOrBlank() -> normalized
            hadMessage -> "credentials_rejected"
            else -> "empty_token"
        }
    }
}
