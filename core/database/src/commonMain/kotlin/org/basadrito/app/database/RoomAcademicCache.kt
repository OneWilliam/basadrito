package org.basadrito.app.database

import androidx.sqlite.SQLiteException
import kotlinx.coroutines.flow.*
import org.basadrito.app.data.cache.*
import org.basadrito.app.domain.academic.AcademicSnapshot

class RoomAcademicCache(private val database: AcademicDatabase) : AcademicCache {
    override fun observe(owner: AccountOwner): Flow<AcademicSnapshot?> = database.academicOverviewDao()
        .observe(owner.id.value).map { it?.toSnapshot() }.distinctUntilChanged().catch {
            if (it is SQLiteException) throw CourseCacheStorageException(it)
            throw it
        }
    override suspend fun read(owner: AccountOwner): AcademicSnapshot? = storage {
        database.academicOverviewDao().read(owner.id.value)?.toSnapshot()
    }
    override suspend fun replace(owner: AccountOwner, snapshot: AcademicSnapshot, isCurrent: () -> Boolean): Boolean =
        storage { database.academicOverviewDao().replace(owner, snapshot, isCurrent) }
    private suspend fun <T> storage(block: suspend () -> T): T = try { block() }
        catch (error: SQLiteException) { throw CourseCacheStorageException(error) }
}
