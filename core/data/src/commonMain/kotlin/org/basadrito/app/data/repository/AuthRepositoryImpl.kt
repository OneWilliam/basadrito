package org.basadrito.app.data.repository

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.basadrito.app.data.cache.*
import org.basadrito.app.data.diagnostics.*
import org.basadrito.app.data.http.HttpStatusFailure
import org.basadrito.app.data.intranet.IntranetLoginFailure
import org.basadrito.app.data.intranet.IntranetLoginStep
import org.basadrito.app.data.intranet.IntranetSessionExpired
import org.basadrito.app.data.moodle.MoodleSessionExpired
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.auth.AccountDeletionPendingException
import org.basadrito.app.domain.auth.AuthRepository
import org.basadrito.app.domain.auth.IntranetRequirement
import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.domain.auth.SessionRecoveryException
import org.basadrito.app.domain.auth.SessionRecoveryFailure
import org.basadrito.app.domain.auth.StudentIdentity
import org.basadrito.app.domain.auth.UniversityCode

class AuthRepositoryImpl(
    private val session: AcademicSession,
    private val diagnostics: AuthenticationDiagnostics = ConsoleAuthenticationDiagnostics,
    private val cache: CourseCache = NoCourseCache,
    private val storageDiagnostics: StorageDiagnostics = ConsoleStorageDiagnostics,
    private val accountFiles: AccountFileCleanup? = null,
) : AuthRepository {
    override suspend fun localAccounts():
        Result<List<org.basadrito.app.domain.auth.AccountIdentity>> {
        val connection =
            session.authenticated()
                ?: return Result.failure(
                    IllegalStateException("Inicia sesión para ver tus cuentas.")
                )
        return try {
            val accounts = requireNotNull(session.identities).list()
            session.requireCurrent(connection)
            Result.success(accounts)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            storageDiagnostics.report(StorageArea.ACCOUNT_IDENTITY, StorageAction.READ, error)
            Result.failure(IllegalStateException("No se pudieron consultar las cuentas guardadas."))
        }
    }

    override suspend fun signIn(
        username: String,
        moodlePassword: String,
        intranetPassword: String,
    ): Result<PortalAccess> {
        val candidate = session.begin()
        var provider = AuthenticationProvider.MOODLE
        return try {
            recoverPendingDeletions(candidate, accountFiles?.pending().orEmpty())
            val moodle = candidate.clients.moodle.login(username, moodlePassword).getOrThrow()
            provider = AuthenticationProvider.INTRANET
            val intranetReady =
                try {
                    candidate.clients.intranet
                        .login(username, intranetPassword.ifBlank { moodlePassword })
                        .getOrThrow()
                    true
                } catch (required: IntranetLoginFailure) {
                    if (required.step != IntranetLoginStep.EVALUATION_REQUIRED) throw required
                    false
                }
            val identities =
                session.identities ?: error("El almacenamiento de cuentas no está disponible.")
            candidate.account =
                identities.resolve(
                    UniversityCode(username.trim()),
                    MoodleIdentity(UNJBG_MOODLE_PROVIDER, moodle.userId),
                ) {
                    session.isCurrent(candidate)
                }
            if (!session.activate(candidate, moodle))
                throw CancellationException("Operación cancelada")
            candidate.allowOfflineRead = intranetReady
            val remembered = session.persist(candidate)
            session.requireCurrent(candidate)
            Result.success(
                PortalAccess(
                    StudentIdentity(
                        requireNotNull(candidate.account).universityCode.value,
                        moodle.fullName,
                    ),
                    intranetAvailable = intranetReady,
                    accountId = requireNotNull(candidate.account).id,
                    intranetRequirement =
                        if (intranetReady) null else IntranetRequirement.TEACHER_EVALUATION,
                    sessionRemembered = remembered,
                )
            )
        } catch (cancelled: CancellationException) {
            session.discard(candidate)
            throw cancelled
        } catch (error: Exception) {
            session.discard(candidate)

            if (error is AccountIdentityStorageException) {
                storageDiagnostics.report(StorageArea.ACCOUNT_IDENTITY, StorageAction.WRITE, error)
                return Result.failure(
                    IllegalStateException("No se pudo abrir la cuenta local. Intenta nuevamente.")
                )
            }
            if (error is AccountIdentityConflictException) {
                return Result.failure(
                    IllegalStateException(
                        "El código universitario no coincide con la cuenta Moodle guardada."
                    )
                )
            }

            diagnostics.report(authenticationDiagnostic(provider, error))
            val service = if (provider == AuthenticationProvider.MOODLE) "Moodle" else "Intranet"
            Result.failure(
                IllegalStateException(
                    "No se pudo iniciar sesión en $service. Revisa tus datos y conexión."
                )
            )
        }
    }

    override suspend fun restoreSession(): Result<PortalAccess?> {
        val candidate = session.beginRestoration()
        val saved =
            try {
                val pending = accountFiles?.pending().orEmpty()
                val previous = session.saved(candidate)
                if (
                    pending.isNotEmpty() &&
                        previous != null &&
                        (previous.universityCode == null ||
                            pending.any {
                                it.account.universityCode.value == previous.universityCode
                            })
                ) {
                    session.forgetSaved(candidate)
                    recoverPendingDeletions(candidate, pending)
                    null
                } else {
                    recoverPendingDeletions(candidate, pending)
                    previous
                }
            } catch (cancelled: CancellationException) {
                session.discard(candidate)
                throw cancelled
            } catch (error: Exception) {
                session.discard(candidate)
                storageDiagnostics.report(StorageArea.SESSION_STORE, StorageAction.READ, error)
                return Result.failure(SessionRecoveryException(SessionRecoveryFailure.STORAGE))
            }
        if (saved == null) {
            session.discard(candidate)
            return Result.success(null)
        }
        var provider = AuthenticationProvider.MOODLE
        return try {
            if (saved.version != 1 || saved.moodle.token.isBlank() || saved.moodle.userId <= 0)
                throw MoodleSessionExpired()
            candidate.cookies.restore(saved.cookies)
            val site = candidate.clients.moodle.getSiteInfo(saved.moodle.token).getOrThrow()
            check(site.userId > 0) { "Moodle no devolvió una identidad reconocible." }
            // A token that now identifies somebody else must never restore the saved account.
            if (site.userId != saved.moodle.userId) throw MoodleSessionExpired()
            val moodle =
                saved.moodle.copy(
                    username = site.username.ifBlank { saved.moodle.username },
                    fullName =
                        site.fullname
                            .ifBlank { "${site.firstName} ${site.lastName}".trim() }
                            .ifBlank { saved.moodle.fullName },
                )
            candidate.account =
                (session.identities ?: throw MoodleSessionExpired()).let { identities ->
                    val identity = MoodleIdentity(UNJBG_MOODLE_PROVIDER, moodle.userId)
                    val account =
                        identities.find(identity)
                            ?: saved.universityCode?.let { code ->
                                identities.resolve(UniversityCode(code), identity) {
                                    session.isCurrent(candidate)
                                }
                            }
                            ?: throw MoodleSessionExpired()
                    if (
                        saved.universityCode != null &&
                            saved.universityCode != account.universityCode.value
                    ) {
                        throw MoodleSessionExpired()
                    }
                    account
                }
            provider = AuthenticationProvider.INTRANET
            val intranetReady =
                try {
                    candidate.clients.intranet.checkAccess().getOrThrow()
                    true
                } catch (required: IntranetLoginFailure) {
                    if (required.step != IntranetLoginStep.EVALUATION_REQUIRED) throw required
                    false
                }
            if (!session.activate(candidate, moodle))
                throw CancellationException("Operación cancelada")
            candidate.allowOfflineRead = intranetReady
            val remembered = session.persist(candidate)
            session.requireCurrent(candidate)
            Result.success(
                PortalAccess(
                    StudentIdentity(
                        requireNotNull(candidate.account).universityCode.value,
                        moodle.fullName,
                    ),
                    intranetAvailable = intranetReady,
                    accountId = requireNotNull(candidate.account).id,
                    intranetRequirement =
                        if (intranetReady) null else IntranetRequirement.TEACHER_EVALUATION,
                    sessionRemembered = remembered,
                )
            )
        } catch (cancelled: CancellationException) {
            session.discard(candidate)
            throw cancelled
        } catch (error: Exception) {
            session.requireCurrent(candidate)
            if (error is AccountIdentityStorageException) {
                session.discard(candidate)
                storageDiagnostics.report(StorageArea.ACCOUNT_IDENTITY, StorageAction.READ, error)
                return Result.failure(SessionRecoveryException(SessionRecoveryFailure.STORAGE))
            }
            val causes = generateSequence(error as Throwable) { it.cause }.take(8).toList()
            val expired = causes.any {
                it is MoodleSessionExpired ||
                    it is IntranetSessionExpired ||
                    it is ResponseException && it.response.status.value in setOf(401, 403) ||
                    it is HttpStatusFailure && it.status in setOf(401, 403)
            }
            val unavailable = causes.any {
                it is kotlinx.io.IOException ||
                    it is HttpRequestTimeoutException ||
                    it is ResponseException && it.response.status.value in 500..599 ||
                    it is HttpStatusFailure && it.status in 500..599
            }
            var localAccessRestored = false
            try {
                diagnostics.report(authenticationDiagnostic(provider, error))
                if (!expired && unavailable && saved.allowOfflineRead) {
                    candidate.account =
                        try {
                            session.identities?.find(
                                MoodleIdentity(UNJBG_MOODLE_PROVIDER, saved.moodle.userId)
                            )
                        } catch (storageError: AccountIdentityStorageException) {
                            storageDiagnostics.report(
                                StorageArea.ACCOUNT_IDENTITY,
                                StorageAction.READ,
                                storageError,
                            )
                            return Result.failure(
                                SessionRecoveryException(SessionRecoveryFailure.STORAGE)
                            )
                        }
                    if (
                        candidate.account == null ||
                            saved.universityCode != candidate.account?.universityCode?.value
                    ) {
                        return Result.failure(
                            SessionRecoveryException(SessionRecoveryFailure.EXPIRED)
                        )
                    }
                    val local =
                        try {
                            cache.read(AccountOwner(requireNotNull(candidate.account).id))
                        } catch (storageError: CacheStorageException) {
                            storageDiagnostics.report(
                                StorageArea.COURSE_CACHE,
                                StorageAction.READ,
                                storageError,
                            )
                            return Result.failure(
                                SessionRecoveryException(SessionRecoveryFailure.STORAGE)
                            )
                        }
                    session.requireCurrent(candidate)
                    if (local != null) {
                        candidate.mode = AccessMode.LOCAL_ONLY
                        if (!session.activate(candidate, saved.moodle))
                            throw CancellationException("La sesión cambió.")
                        localAccessRestored = true
                        return Result.success(
                            PortalAccess(
                                StudentIdentity(
                                    requireNotNull(candidate.account).universityCode.value,
                                    saved.moodle.fullName,
                                ),
                                intranetAvailable = false,
                                accountId = requireNotNull(candidate.account).id,
                                sessionRemembered = true,
                                mode = AccessMode.LOCAL_ONLY,
                            )
                        )
                    }
                }
                if (expired) {
                    try {
                        session.forgetSaved(candidate)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (storageError: Exception) {
                        storageDiagnostics.report(
                            StorageArea.SESSION_STORE,
                            StorageAction.CLEAR,
                            storageError,
                        )
                        return Result.failure(
                            SessionRecoveryException(SessionRecoveryFailure.STORAGE)
                        )
                    }
                }
                Result.failure(
                    SessionRecoveryException(
                        if (expired) SessionRecoveryFailure.EXPIRED
                        else SessionRecoveryFailure.TEMPORARY
                    )
                )
            } finally {
                if (!localAccessRestored) session.discard(candidate)
            }
        }
    }

    override suspend fun deleteCurrentAccountData(): Result<Unit> {
        val connection =
            session.authenticated()
                ?: return Result.failure(
                    IllegalStateException("Inicia sesión para borrar tus datos.")
                )
        val account =
            connection.account
                ?: return Result.failure(IllegalStateException("No hay una cuenta local activa."))
        val identities =
            session.identities
                ?: return Result.failure(
                    IllegalStateException("El almacenamiento de cuentas no está disponible.")
                )
        var deletionCommitted = false
        return try {
            accountFiles?.markPending(account)
            session.requireCurrent(connection)
            identities.delete(account.id) { session.isCurrent(connection) }
            deletionCommitted = true
            session.clearIfCurrent(connection)
            val cleanupComplete =
                withContext(NonCancellable) {
                    try {
                        accountFiles?.delete(account.id)
                        accountFiles?.clearPending(account.id)
                        true
                    } catch (error: Exception) {
                        storageDiagnostics.report(
                            StorageArea.ACCOUNT_IDENTITY,
                            StorageAction.CLEAR,
                            error,
                        )
                        false
                    }
                }
            if (cleanupComplete) Result.success(Unit)
            else Result.failure(AccountDeletionPendingException())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            storageDiagnostics.report(StorageArea.ACCOUNT_IDENTITY, StorageAction.CLEAR, error)
            Result.failure(
                if (deletionCommitted) AccountDeletionPendingException()
                else IllegalStateException("No se pudieron borrar los datos de la cuenta.")
            )
        }
    }

    private suspend fun recoverPendingDeletions(
        candidate: AcademicSession.Connection,
        entries: List<PendingAccountDeletion>,
    ) {
        val files = accountFiles ?: return
        val identities =
            session.identities ?: error("El almacenamiento de cuentas no está disponible.")
        for (entry in entries) {
            session.requireCurrent(candidate)
            identities.delete(entry.account.id) { session.isCurrent(candidate) }
            session.requireCurrent(candidate)
            files.delete(entry.account.id)
            files.clearPending(entry.account.id)
        }
    }

    override fun signOut() = session.clear()
}
