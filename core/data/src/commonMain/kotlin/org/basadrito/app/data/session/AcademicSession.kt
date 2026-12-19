package org.basadrito.app.data.session

import io.ktor.client.plugins.cookies.CookiesStorage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import org.basadrito.app.data.cache.AccountIdentityStore
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.data.cache.UNJBG_MOODLE_PROVIDER
import org.basadrito.app.data.di.IntegrationClients
import org.basadrito.app.data.diagnostics.*
import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.http.createHttpClient
import org.basadrito.app.data.intranet.readCourseGrades
import org.basadrito.app.data.moodle.dto.MoodleSession
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.auth.AccountIdentity

class AcademicSession(
    private val store: SessionStore = NoSessionStore,
    private val diagnostics: StorageDiagnostics = ConsoleStorageDiagnostics,
    internal val identities: AccountIdentityStore? = null,
    private val createClients: (CookiesStorage) -> IntegrationClients = {
        IntegrationClients(createHttpClient(it))
    },
) {
    internal class Connection(
        val clients: IntegrationClients,
        val cookies: SessionCookieStorage,
        var moodle: MoodleSession? = null,
        var account: AccountIdentity? = null,
        var mode: AccessMode = AccessMode.VERIFIED,
        var allowOfflineRead: Boolean = false,
    ) {
        // Work belongs to this login, so leaving a screen cannot cancel another screen's refresh.
        var identity: Login? = null
        val workScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    private val connection = MutableStateFlow<Connection?>(null)
    private val active = MutableStateFlow<Connection?>(null)

    /** Cada inicio invalida las sesiones de transporte anteriores, incluso para la misma cuenta. */
    class Login internal constructor(val id: org.basadrito.app.domain.auth.AccountId)

    val currentLogin: Login?
        get() = active.value?.identity

    val logins
        get() = active.map { it?.identity }

    // Replaced at every login, restoration and sign-out, including a sign-out with no
    // live transport yet. A cold worker must not publish a snapshot from a superseded login.
    private val sessionEpoch = MutableStateFlow(Any())

    /**
     * Reads grades using the already verified on-device session. A cold process borrows
     * saved cookies in an isolated transport: it never activates a login or writes cookies.
     */
    suspend fun readGradesForBackground(
        period: String,
        publish: (String, List<CourseGradeDetail>) -> Unit,
    ): Result<Unit> = apiCall {
        val epoch = sessionEpoch.value
        val current = connection.value
        if (current != null) {
            val login = active.value?.takeIf { it === current }?.identity ?: return@apiCall
            if (current.mode == AccessMode.LOCAL_ONLY || !current.allowOfflineRead) return@apiCall
            val grades = current.clients.intranet.readCourseGrades(period)
            currentCoroutineContext().ensureActive()
            if (sessionEpoch.value === epoch && isCurrent(current)) publish(login.id.value, grades)
            return@apiCall
        }
        val saved = store.load()?.takeIf { it.allowOfflineRead } ?: return@apiCall
        val account = identities?.find(MoodleIdentity(UNJBG_MOODLE_PROVIDER, saved.moodle.userId))
            ?: return@apiCall
        if (saved.universityCode != account.universityCode.value ||
            sessionEpoch.value !== epoch || connection.value != null
        ) return@apiCall

        val cookies = SessionCookieStorage()
        cookies.restore(saved.cookies)
        val clients = createClients(cookies)
        try {
            val grades = clients.intranet.readCourseGrades(period)
            val unchanged = store.load() == saved
            currentCoroutineContext().ensureActive()
            if (unchanged && sessionEpoch.value === epoch && connection.value == null) {
                publish(account.id.value, grades)
            }
        } finally {
            clients.close()
        }
    }

    internal val activeConnection = active.asStateFlow()

    internal fun begin(): Connection {
        clear()
        return newConnection()
    }

    internal fun beginRestoration(): Connection {
        releaseMemory()
        return newConnection()
    }

    private fun newConnection(): Connection {
        val cookies = SessionCookieStorage()
        val candidate = Connection(createClients(cookies), cookies)
        cookies.onChanged = { snapshot -> persist(candidate, snapshot) }
        connection.value = candidate
        return candidate
    }

    internal fun activate(candidate: Connection, moodle: MoodleSession): Boolean {
        if (!isCurrent(candidate)) {
            return false
        }

        candidate.moodle = moodle
        if (!isCurrent(candidate)) {
            candidate.moodle = null
            return false
        }
        candidate.identity = candidate.account?.let { Login(it.id) }
        active.value = candidate
        if (!isCurrent(candidate)) {
            active.compareAndSet(candidate, null)
            return false
        }
        return true
    }

    internal fun authenticated(): Connection? = connection.value?.takeIf { it.moodle != null }

    internal fun isCurrent(candidate: Connection): Boolean {
        return connection.value === candidate
    }

    internal suspend fun saved(candidate: Connection): SavedSession? =
        store.load().also { requireCurrent(candidate) }

    internal suspend fun persist(candidate: Connection): Boolean =
        candidate.cookies.withSnapshot { persist(candidate, it) }

    private suspend fun persist(candidate: Connection, cookies: List<SavedCookie>): Boolean {
        if (candidate.mode == AccessMode.LOCAL_ONLY) return false
        val moodle = candidate.moodle ?: return false
        if (!isCurrent(candidate)) return false
        return try {
            store.save(
                SavedSession(
                    moodle,
                    cookies,
                    allowOfflineRead = candidate.allowOfflineRead,
                    universityCode = candidate.account?.universityCode?.value,
                )
            ) {
                isCurrent(candidate) && candidate.moodle != null
            } && isCurrent(candidate)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            diagnostics.report(StorageArea.SESSION_STORE, StorageAction.WRITE, error)
            false // The login result explicitly marks that access was not remembered.
        }
    }

    internal fun requireCurrent(candidate: Connection) {
        if (!isCurrent(candidate)) throw CancellationException("La sesión cambió.")
    }

    internal fun forgetSaved(candidate: Connection) {
        store.clear { isCurrent(candidate) }
    }

    internal fun discard(candidate: Connection) {
        if (connection.compareAndSet(candidate, null)) {
            close(candidate)
        }
    }

    internal fun clear() {
        releaseMemory()
        store.clear()
    }

    internal fun clearIfCurrent(candidate: Connection) {
        if (connection.compareAndSet(candidate, null)) {
            sessionEpoch.value = Any()
            close(candidate)
            store.clear { connection.value == null }
        }
    }

    private fun releaseMemory() {
        sessionEpoch.value = Any()
        connection.getAndUpdate { null }?.let(::close)
    }

    /** Release process resources without deleting saved access; only signOut clears the store. */
    fun close() = releaseMemory()

    private fun close(candidate: Connection) {
        active.compareAndSet(candidate, null)
        candidate.workScope.cancel()
        candidate.moodle = null
        candidate.account = null
        candidate.clients.close()
    }
}
