package org.basadrito.app.data.cache

import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

/** Verified Moodle identity. The provider includes the Moodle server's identity. */
data class MoodleIdentity(val provider: String, val userId: Int) {
    init {
        require(provider.isNotBlank() && userId > 0)
    }
}

/** Recoverable local storage failure, distinct from an identity conflict. */
class AccountIdentityStorageException(cause: Exception) :
    Exception("No se pudo acceder a las cuentas locales.", cause)

/** An external identity cannot silently move between local accounts. */
class AccountIdentityConflictException :
    IllegalStateException("La identidad externa no coincide con la cuenta local.")

/** Resolve or create an account and bind its Moodle identity atomically. */
interface AccountIdentityStore {
    suspend fun resolve(
        code: UniversityCode,
        moodle: MoodleIdentity,
        isCurrent: () -> Boolean,
    ): AccountIdentity

    suspend fun find(moodle: MoodleIdentity): AccountIdentity?

    suspend fun delete(accountId: AccountId, isCurrent: () -> Boolean)

    suspend fun list(): List<AccountIdentity> = emptyList()
}

data class PendingAccountDeletion(val account: AccountIdentity)

/** Deletes only app-owned files of the selected account. */
fun interface AccountFileCleanup {
    suspend fun delete(accountId: AccountId)

    suspend fun markPending(account: AccountIdentity) = Unit

    suspend fun pending(): List<PendingAccountDeletion> = emptyList()

    suspend fun clearPending(accountId: AccountId) = Unit
}
