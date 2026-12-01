package org.basadrito.app.data

import org.basadrito.app.data.cache.AccountIdentityStore
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.data.moodle.dto.MoodleSession
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

internal fun testOwner(userId: Int) = AccountOwner(AccountId("fixture-$userId"))

internal fun AcademicSession.activateFixture(
    candidate: AcademicSession.Connection,
    moodle: MoodleSession,
): Boolean {
    if (moodle.userId > 0)
        candidate.account =
            AccountIdentity(
                AccountId("fixture-${moodle.userId}"),
                UniversityCode("fixture-${moodle.userId}"),
            )
    return activate(candidate, moodle)
}

internal class TestIdentityStore : AccountIdentityStore {
    private val accounts = mutableMapOf<MoodleIdentity, AccountIdentity>()
    var findFailure: Exception? = null

    override suspend fun resolve(
        code: UniversityCode,
        moodle: MoodleIdentity,
        isCurrent: () -> Boolean,
    ): AccountIdentity {
        check(isCurrent())
        return accounts.getOrPut(moodle) {
            AccountIdentity(AccountId("fixture-${moodle.userId}"), code)
        }
    }

    override suspend fun find(moodle: MoodleIdentity): AccountIdentity? {
        findFailure?.let { throw it }
        return accounts[moodle]
    }

    override suspend fun delete(accountId: AccountId, isCurrent: () -> Boolean) {
        check(isCurrent())
        accounts.entries.removeAll { it.value.id == accountId }
    }
}
