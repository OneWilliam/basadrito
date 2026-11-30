package org.basadrito.app.data.cache

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.basadrito.app.domain.courses.CourseSummary

data class CachedCourses(val courses: List<CourseSummary>, val updatedAtMillis: Long)

/** Recoverable storage failure. A null read means absence, never an unsuccessful query. */
class CacheStorageException(cause: Exception) :
    Exception("No se pudo acceder al almacenamiento local.", cause)

/** Storage failures use CacheStorageException; cancellation and programming errors propagate. */
interface CourseCache {
    fun observe(owner: AccountOwner): Flow<CachedCourses?> = flow { emit(read(owner)) }

    suspend fun read(owner: AccountOwner): CachedCourses?

    suspend fun replace(
        owner: AccountOwner,
        snapshot: CachedCourses,
        isCurrent: () -> Boolean,
    ): Boolean

    suspend fun delete(owner: AccountOwner)
}

object NoCourseCache : CourseCache {
    override suspend fun read(owner: AccountOwner): CachedCourses? = null

    override suspend fun replace(
        owner: AccountOwner,
        snapshot: CachedCourses,
        isCurrent: () -> Boolean,
    ) = false

    override suspend fun delete(owner: AccountOwner) = Unit
}

const val UNJBG_MOODLE_PROVIDER = "moodle:unjbg"
