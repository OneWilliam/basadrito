package org.basadrito.app.database

import androidx.room.*
import androidx.sqlite.SQLiteException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid
import org.basadrito.app.data.cache.AccountIdentityConflictException
import org.basadrito.app.data.cache.AccountIdentityStorageException
import org.basadrito.app.data.cache.AccountIdentityStore
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

@Entity(tableName = "accounts", indices = [Index(value = ["universityCode"], unique = true)])
data class LocalAccountEntity(@PrimaryKey val id: String, val universityCode: String)

@Entity(
    tableName = "moodle_identities",
    primaryKeys = ["provider", "userId"],
    indices = [Index(value = ["accountId", "provider"], unique = true)],
    foreignKeys =
        [
            ForeignKey(
                entity = LocalAccountEntity::class,
                parentColumns = ["id"],
                childColumns = ["accountId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class MoodleIdentityEntity(val provider: String, val userId: Int, val accountId: String)

@Dao
abstract class AccountIdentityDao {
    @Query("SELECT * FROM accounts WHERE universityCode = :code")
    abstract suspend fun byCode(code: String): LocalAccountEntity?

    @Query("SELECT * FROM accounts ORDER BY universityCode")
    abstract suspend fun all(): List<LocalAccountEntity>

    @Query(
        "SELECT a.* FROM accounts a INNER JOIN moodle_identities m ON m.accountId = a.id WHERE m.provider = :provider AND m.userId = :userId"
    )
    abstract suspend fun byMoodle(provider: String, userId: Int): LocalAccountEntity?

    @Query("SELECT * FROM moodle_identities WHERE accountId = :accountId AND provider = :provider")
    abstract suspend fun identityFor(accountId: String, provider: String): MoodleIdentityEntity?

    @Insert abstract suspend fun insertAccount(account: LocalAccountEntity)

    @Insert abstract suspend fun insertMoodle(identity: MoodleIdentityEntity)

    @Query("DELETE FROM accounts WHERE id = :accountId")
    abstract suspend fun deleteAccount(accountId: String)

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    @Transaction
    open suspend fun resolve(
        code: UniversityCode,
        moodle: MoodleIdentity,
        current: () -> Boolean,
    ): AccountIdentity {
        if (!current()) throw CancellationException("La sesión cambió.")
        val existing = byCode(code.value)
        val linked = byMoodle(moodle.provider, moodle.userId)
        if (linked != null && linked.universityCode != code.value)
            throw AccountIdentityConflictException()
        val account =
            existing
                ?: LocalAccountEntity(Uuid.random().toString(), code.value).also {
                    insertAccount(it)
                }
        val previous = identityFor(account.id, moodle.provider)
        if (previous != null && previous.userId != moodle.userId)
            throw AccountIdentityConflictException()
        if (previous == null)
            insertMoodle(MoodleIdentityEntity(moodle.provider, moodle.userId, account.id))
        if (!current()) throw CancellationException("La sesión cambió.")
        return AccountIdentity(AccountId(account.id), UniversityCode(account.universityCode))
    }

    @Transaction
    open suspend fun delete(id: AccountId, current: () -> Boolean) {
        if (!current()) throw CancellationException("La sesión cambió.")
        deleteAccount(id.value)
        if (!current()) throw CancellationException("La sesión cambió.")
    }
}

class RoomAccountIdentityStore(private val database: AcademicDatabase) : AccountIdentityStore {
    override suspend fun list(): List<AccountIdentity> = storage {
        database.accountIdentityDao().all().map {
            AccountIdentity(AccountId(it.id), UniversityCode(it.universityCode))
        }
    }

    override suspend fun resolve(
        code: UniversityCode,
        moodle: MoodleIdentity,
        isCurrent: () -> Boolean,
    ): AccountIdentity = storage { database.accountIdentityDao().resolve(code, moodle, isCurrent) }

    override suspend fun find(moodle: MoodleIdentity): AccountIdentity? = storage {
        database.accountIdentityDao().byMoodle(moodle.provider, moodle.userId)?.let {
            AccountIdentity(AccountId(it.id), UniversityCode(it.universityCode))
        }
    }

    override suspend fun delete(accountId: AccountId, isCurrent: () -> Boolean) = storage {
        database.accountIdentityDao().delete(accountId, isCurrent)
    }

    private suspend fun <T> storage(block: suspend () -> T): T =
        try {
            block()
        } catch (error: SQLiteException) {
            throw AccountIdentityStorageException(error)
        }
}
