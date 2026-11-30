package org.basadrito.app.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import org.basadrito.app.data.cache.AccountFileCleanup
import org.basadrito.app.data.cache.AccountIdentityStore
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.data.cache.PendingAccountDeletion
import org.basadrito.app.data.di.IntegrationClients
import org.basadrito.app.data.http.createHttpClient
import org.basadrito.app.data.repository.AuthRepositoryImpl
import org.basadrito.app.data.repository.AuthenticationDiagnostics
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.data.session.NoSessionStore
import org.basadrito.app.data.session.SavedSession
import org.basadrito.app.data.session.SessionStore
import org.basadrito.app.domain.auth.AccountDeletionPendingException
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

class AuthRepositoryTest {
    @Test
    fun failedIdentityDeletionKeepsJournalAndRetriesBeforeLogin() = runTest {
        val underlying = TestIdentityStore()
        var failDelete = true
        val identities =
            object : AccountIdentityStore by underlying {
                override suspend fun delete(accountId: AccountId, isCurrent: () -> Boolean) {
                    if (failDelete) error("fixture storage failure")
                    underlying.delete(accountId, isCurrent)
                }
            }
        val fixture = Fixture(identities = identities)
        val files = Journal()
        val auth = AuthRepositoryImpl(fixture.session, accountFiles = files)
        try {
            auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            assertTrue(auth.deleteCurrentAccountData().isFailure)
            assertTrue(files.pending().isNotEmpty())
            assertTrue(identities.find(MoodleIdentity("moodle:unjbg", 12)) != null)
            failDelete = false
            auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            assertTrue(files.pending().isEmpty())
            assertEquals(1, files.deleted)
        } finally {
            auth.signOut()
        }
    }

    @Test
    fun failedSessionClearKeepsJournalAndPreventsRestoringDeletedAccount() = runTest {
        val store =
            object : SessionStore {
                var value: SavedSession? = null
                var failClear = false

                override suspend fun load() = value

                override suspend fun save(
                    session: SavedSession,
                    isCurrent: () -> Boolean,
                ): Boolean {
                    if (!isCurrent()) return false
                    value = session
                    return true
                }

                override fun clear(isCurrent: () -> Boolean) {
                    if (failClear) error("fixture session failure")
                    if (isCurrent()) value = null
                }
            }
        val fixture = Fixture(sessionStore = store)
        val files = Journal()
        val auth = AuthRepositoryImpl(fixture.session, accountFiles = files)
        try {
            auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            store.failClear = true
            assertIs<AccountDeletionPendingException>(
                auth.deleteCurrentAccountData().exceptionOrNull()
            )
            assertTrue(files.pending().isNotEmpty())
            assertTrue(auth.restoreSession().isFailure)
            assertTrue(files.pending().isNotEmpty())
            store.failClear = false
            assertEquals(null, auth.restoreSession().getOrThrow())
            assertEquals(null, store.value)
            assertTrue(files.pending().isEmpty())
        } finally {
            store.failClear = false
            auth.signOut()
        }
    }

    private class Journal : AccountFileCleanup {
        var marker: PendingAccountDeletion? = null
        var deleted = 0

        override suspend fun markPending(account: AccountIdentity) {
            marker = PendingAccountDeletion(account)
        }

        override suspend fun pending() = listOfNotNull(marker)

        override suspend fun clearPending(accountId: AccountId) {
            marker = null
        }

        override suspend fun delete(accountId: AccountId) {
            deleted++
        }
    }

    @Test
    fun interruptedFileCleanupIsRetriedBeforeNextLogin() = runTest {
        val identities = TestIdentityStore()
        val fixture = Fixture(identities = identities)
        var marker: PendingAccountDeletion? = null
        var failCleanup = true
        var attempts = 0
        val files =
            object : AccountFileCleanup {
                override suspend fun markPending(account: AccountIdentity) {
                    marker = PendingAccountDeletion(account)
                }

                override suspend fun pending() = listOfNotNull(marker)

                override suspend fun clearPending(accountId: AccountId) {
                    marker = null
                }

                override suspend fun delete(accountId: AccountId) {
                    attempts++
                    if (failCleanup) throw IllegalStateException("fixture")
                }
            }
        val auth = AuthRepositoryImpl(fixture.session, accountFiles = files)
        try {
            auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            assertIs<AccountDeletionPendingException>(
                auth.deleteCurrentAccountData().exceptionOrNull()
            )
            assertTrue(marker != null)
            assertEquals(null, identities.find(MoodleIdentity("moodle:unjbg", 12)))
            failCleanup = false
            auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            assertEquals(2, attempts)
            assertEquals(null, marker)
        } finally {
            auth.signOut()
        }
    }

    @Test
    fun diagnosticCancellationPropagatesAfterProvisionalClientIsClosed() = runTest {
        val fixture = Fixture(Failure.MOODLE_REJECTED)
        val repository =
            AuthRepositoryImpl(
                fixture.session,
                AuthenticationDiagnostics { throw CancellationException("fixture") },
            )
        try {
            assertFailsWith<CancellationException> {
                repository.signIn("student", "fixture", "fixture")
            }
            fixture.clients.single().coroutineContext[Job]!!.join()
            assertFalse(fixture.clients.single().coroutineContext[Job]!!.isActive)
        } finally {
            repository.signOut()
        }
    }

    private enum class Failure {
        NONE,
        MOODLE_REJECTED,
        INTRANET_REJECTED,
        TRANSPORT,
        CANCELLED,
    }

    private class Fixture(
        private val failure: Failure = Failure.NONE,
        identities: AccountIdentityStore? = TestIdentityStore(),
        sessionStore: SessionStore = NoSessionStore,
    ) {
        val clients = mutableListOf<HttpClient>()
        val requests = mutableListOf<String>()
        val session =
            AcademicSession(store = sessionStore, identities = identities) {
                val client =
                    createHttpClient(
                        MockEngine { request ->
                            val path = request.url.encodedPath.ifEmpty { "/" }
                            requests += path
                            when {
                                path.endsWith("token.php") -> {
                                    if (failure == Failure.TRANSPORT)
                                        throw kotlinx.io.IOException("fixture transport")
                                    respond(
                                        if (failure == Failure.MOODLE_REJECTED)
                                            """{"error":"denied"}"""
                                        else """{"token":"fixture-token"}""",
                                        headers =
                                            headersOf(HttpHeaders.ContentType, "application/json"),
                                    )
                                }
                                path.endsWith("server.php") ->
                                    respond(
                                        """{"userid":12,"username":"student","fullname":"Estudiante ficticio"}""",
                                        headers =
                                            headersOf(HttpHeaders.ContentType, "application/json"),
                                    )
                                path == "/login" && request.method == HttpMethod.Get -> {
                                    if (failure == Failure.CANCELLED)
                                        throw CancellationException("fixture cancellation")
                                    respond(
                                        """<input name="__RequestVerificationToken" value="fixture-verification">"""
                                    )
                                }
                                path == "/login" ->
                                    respond(
                                        "",
                                        if (failure == Failure.INTRANET_REJECTED)
                                            HttpStatusCode.Forbidden
                                        else HttpStatusCode.OK,
                                    )
                                path in setOf("", "/") ->
                                    respond(
                                        """<input name="code" value="fixture-code"><input name="state" value="fixture-state">"""
                                    )
                                path == "/signin-oidc" -> respond("OK")
                                path == "/perfil" ->
                                    respond(
                                        """<span class="m-card-profile__name">Estudiante ficticio</span>"""
                                    )
                                else -> error("Solicitud inesperada en fixture")
                            }
                        }
                    )
                clients += client
                IntegrationClients(client)
            }
        val auth = AuthRepositoryImpl(session)
    }

    @Test
    fun identityIsResolvedOnlyAfterBothLogins() = runTest {
        var calls = 0
        val identities =
            object : AccountIdentityStore {
                override suspend fun resolve(
                    code: UniversityCode,
                    moodle: MoodleIdentity,
                    isCurrent: () -> Boolean,
                ): AccountIdentity {
                    assertTrue(isCurrent())
                    assertEquals("2099-000001", code.value)
                    assertEquals(12, moodle.userId)
                    calls++
                    return AccountIdentity(AccountId("local-account"), code)
                }

                override suspend fun find(moodle: MoodleIdentity): AccountIdentity? = null

                override suspend fun delete(accountId: AccountId, isCurrent: () -> Boolean) = Unit
            }
        val rejected = Fixture(Failure.INTRANET_REJECTED, identities)
        try {
            assertTrue(rejected.auth.signIn("2099-000001", "fixture", "fixture").isFailure)
            assertEquals(0, calls)
        } finally {
            rejected.auth.signOut()
        }
        val success = Fixture(identities = identities)
        try {
            val access = success.auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            assertEquals(AccountId("local-account"), access.accountId)
            assertEquals("2099-000001", access.student.username)
            assertEquals(1, calls)
        } finally {
            success.auth.signOut()
        }
    }

    @Test
    fun deletingActiveAccountRemovesOnlyItsIdentityAndEndsSession() = runTest {
        val identities = TestIdentityStore()
        val other = MoodleIdentity("moodle:unjbg", 99)
        identities.resolve(UniversityCode("fixture-other"), other) { true }
        val fixture = Fixture(identities = identities)
        try {
            fixture.auth.signIn("2099-000001", "fixture", "fixture").getOrThrow()
            assertTrue(fixture.auth.deleteCurrentAccountData().isSuccess)
            assertEquals(null, identities.find(MoodleIdentity("moodle:unjbg", 12)))
            assertTrue(identities.find(other) != null)
            assertTrue(fixture.auth.deleteCurrentAccountData().isFailure)
        } finally {
            fixture.auth.signOut()
        }
    }

    @Test
    fun successRequiresBothProvidersAndProtectedProfile() = runTest {
        val fixture = Fixture()
        try {
            val access =
                fixture.auth.signIn("student", "fixture-moodle", "fixture-intranet").getOrThrow()
            assertTrue(access.intranetAvailable)
            assertEquals("Estudiante ficticio", access.student.fullName)
            assertEquals(
                listOf(
                    "/login/token.php",
                    "/webservice/rest/server.php",
                    "/login",
                    "/login",
                    "/",
                    "/signin-oidc",
                    "/perfil",
                ),
                fixture.requests,
            )
            assertTrue(fixture.clients.single().coroutineContext[Job]!!.isActive)
            fixture.auth.signOut()
            fixture.clients.single().coroutineContext[Job]!!.join()
            assertFalse(fixture.clients.single().coroutineContext[Job]!!.isActive)
        } finally {
            fixture.auth.signOut()
        }
    }

    @Test
    fun rejectedProviderOrTransportFailureClosesProvisionalClient() = runTest {
        for (failure in
            listOf(Failure.MOODLE_REJECTED, Failure.INTRANET_REJECTED, Failure.TRANSPORT)) {
            val fixture = Fixture(failure)
            try {
                val result = fixture.auth.signIn("student", "fixture-moodle", "fixture-intranet")
                assertTrue(result.isFailure)
                fixture.clients.single().coroutineContext[Job]!!.join()
                assertFalse(fixture.clients.single().coroutineContext[Job]!!.isActive)
                assertFalse("/perfil" in fixture.requests)
                val message = result.exceptionOrNull()?.message.orEmpty()
                assertFalse(message.contains("fixture-moodle"))
                assertFalse(message.contains("fixture-intranet"))
                assertFalse(message.contains("fixture-token"))
                if (failure != Failure.INTRANET_REJECTED) assertFalse("/login" in fixture.requests)
            } finally {
                fixture.auth.signOut()
            }
        }
    }

    @Test
    fun cancellationPropagatesAndClosesProvisionalClient() = runTest {
        val fixture = Fixture(Failure.CANCELLED)
        try {
            try {
                fixture.auth.signIn("student", "fixture-moodle", "fixture-intranet")
                fail("Se debe propagar CancellationException")
            } catch (_: CancellationException) {
                fixture.clients.single().coroutineContext[Job]!!.join()
                assertFalse(fixture.clients.single().coroutineContext[Job]!!.isActive)
                assertFalse("/signin-oidc" in fixture.requests)
            }
        } finally {
            fixture.auth.signOut()
        }
    }
}
