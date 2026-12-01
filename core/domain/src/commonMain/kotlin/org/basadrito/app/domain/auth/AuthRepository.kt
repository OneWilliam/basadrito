package org.basadrito.app.domain.auth

data class StudentIdentity(val username: String, val fullName: String)

enum class IntranetRequirement {
    TEACHER_EVALUATION
}

/** Local access never asserts that either remote provider has validated the session. */
enum class AccessMode {
    VERIFIED,
    LOCAL_ONLY,
}

data class PortalAccess(
    val student: StudentIdentity,
    val intranetAvailable: Boolean,
    val accountId: AccountId,
    val intranetRequirement: IntranetRequirement? = null,
    val sessionRemembered: Boolean = false,
    val mode: AccessMode = AccessMode.VERIFIED,
)

enum class SessionRecoveryFailure {
    EXPIRED,
    TEMPORARY,
    STORAGE,
}

class AccountDeletionPendingException :
    IllegalStateException(
        "La cuenta se cerró y sus datos se eliminaron de la base. La limpieza de archivos se reintentará al iniciar sesión."
    )

class SessionRecoveryException(val reason: SessionRecoveryFailure) :
    IllegalStateException(
        when (reason) {
            SessionRecoveryFailure.EXPIRED ->
                "Tu acceso guardado ya no es válido. Inicia sesión nuevamente."
            SessionRecoveryFailure.TEMPORARY ->
                "No se pudo comprobar el acceso guardado. Revisa tu conexión e intenta nuevamente."
            SessionRecoveryFailure.STORAGE ->
                "No se pudo abrir el acceso guardado. Puedes reintentar o iniciar sesión nuevamente."
        }
    ) {
    val canRetry: Boolean
        get() = reason != SessionRecoveryFailure.EXPIRED
}

interface AuthRepository {
    suspend fun restoreSession(): Result<PortalAccess?>

    suspend fun signIn(
        username: String,
        moodlePassword: String,
        intranetPassword: String,
    ): Result<PortalAccess>

    /** Deletes the active account's local data and signs it out. */
    suspend fun deleteCurrentAccountData(): Result<Unit>

    suspend fun localAccounts(): Result<List<AccountIdentity>> = Result.success(emptyList())

    fun signOut()
}
