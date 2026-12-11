@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.basadrito.windows

import kotlinx.cinterop.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.data.cache.AccountIdentityStorageException
import org.basadrito.app.data.cache.CacheStorageException
import org.basadrito.app.data.cache.CachedCourses
import org.basadrito.app.data.cache.CourseCache
import org.basadrito.app.domain.courses.CourseSummary

typealias WriteCourse = CPointer<CFunction<(
    COpaquePointer?, Int, CPointer<ByteVar>?, CPointer<ByteVar>?, Long, Long,
) -> Int>>
typealias PopulateCourses = CPointer<CFunction<(COpaquePointer?, WriteCourse?, COpaquePointer?) -> Int>>
typealias ReplaceCourses = CPointer<CFunction<(
    CPointer<ByteVar>?, Long, SaveGuard?, PopulateCourses?, COpaquePointer?,
) -> Int>>

private data class CourseBatch(val data: CachedCourses, val current: () -> Boolean)

private fun stillCurrent(context: COpaquePointer?): Int =
    if (context?.asStableRef<CourseBatch>()?.get()?.current?.invoke() == true) 1 else 0

private fun sendCourses(context: COpaquePointer?, send: WriteCourse?, target: COpaquePointer?): Int {
    if (context == null || send == null) return -1
    val courses = context.asStableRef<CourseBatch>().get().data.courses
    return memScoped {
        for (course in courses) {
            val result = send(
                target,
                course.id,
                course.name.cstr.getPointer(this),
                course.shortName.cstr.getPointer(this),
                course.startsAtEpochSeconds ?: Long.MIN_VALUE,
                course.endsAtEpochSeconds ?: Long.MIN_VALUE,
            )
            if (result != 0) return@memScoped result
        }
        0
    }
}

internal class WindowsCourseCache(
    private val database: WindowsAccountStore,
    private val write: ReplaceCourses,
) : CourseCache {
    private val revision = MutableStateFlow(0)

    override fun observe(owner: AccountOwner) = revision.map { read(owner) }

    override suspend fun read(owner: AccountOwner): CachedCourses? = storage {
        val snapshot = database.ask(4, owner.id.value)
        if (snapshot == JsonNull) return@storage null
        val fields = snapshot.jsonObject
        CachedCourses(
            fields.getValue("courses").jsonArray.map { entry ->
                val values = entry.jsonObject
                CourseSummary(
                    values.getValue("id").jsonPrimitive.int,
                    values.getValue("name").jsonPrimitive.content,
                    values.getValue("shortName").jsonPrimitive.content,
                    values.getValue("startsAtEpochSeconds").jsonPrimitive.longOrNull,
                    values.getValue("endsAtEpochSeconds").jsonPrimitive.longOrNull,
                )
            },
            fields.getValue("updatedAtMillis").jsonPrimitive.long,
        )
    }

    override suspend fun replace(
        owner: AccountOwner,
        snapshot: CachedCourses,
        isCurrent: () -> Boolean,
    ): Boolean = withContext(Dispatchers.Default) {
        memScoped {
            val batch = StableRef.create(CourseBatch(snapshot, isCurrent))
            val result = try {
                write(
                    owner.id.value.cstr.getPointer(this),
                    snapshot.updatedAtMillis,
                    staticCFunction(::stillCurrent),
                    staticCFunction(::sendCourses),
                    batch.asCPointer(),
                )
            } finally {
                batch.dispose()
            }
            when (result) {
                0 -> { revision.update { it + 1 }; true }
                2 -> false
                else -> throw CacheStorageException(IllegalStateException("No se pudieron guardar los cursos."))
            }
        }
    }

    override suspend fun delete(owner: AccountOwner) {
        storage { database.ask(5, owner.id.value) }
        revision.update { it + 1 }
    }

    private suspend fun <T> storage(action: suspend () -> T): T = try {
        action()
    } catch (error: AccountIdentityStorageException) {
        throw CacheStorageException(error)
    }
}