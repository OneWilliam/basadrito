package org.basadrito.app.database

import androidx.room.*
import androidx.sqlite.SQLiteException
import kotlin.coroutines.cancellation.CancellationException
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.data.cache.CacheStorageException
import org.basadrito.app.data.cache.CourseFileCache
import org.basadrito.app.domain.academic.DownloadedCourseFile

@Entity(
    tableName = "downloaded_course_files",
    primaryKeys = ["accountId", "courseId", "fileId"],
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
data class DownloadedCourseFileEntity(
    val accountId: String,
    val courseId: Int,
    val fileId: String,
    val name: String,
    val mimeType: String,
)

@Dao
abstract class CourseFileDao {
    @Query(
        "SELECT * FROM downloaded_course_files WHERE accountId = :accountId AND courseId = :courseId ORDER BY name, fileId"
    )
    abstract suspend fun list(accountId: String, courseId: Int): List<DownloadedCourseFileEntity>

    @Upsert abstract suspend fun put(file: DownloadedCourseFileEntity)

    @Transaction
    open suspend fun save(
        owner: AccountOwner,
        courseId: Int,
        file: DownloadedCourseFile,
        current: () -> Boolean,
    ) {
        if (!current()) throw CancellationException("La cuenta cambió.")
        put(DownloadedCourseFileEntity(owner.id.value, courseId, file.id, file.name, file.mimeType))
        if (!current()) throw CancellationException("La cuenta cambió.")
    }
}

class RoomCourseFileCache(private val database: AcademicDatabase) : CourseFileCache {
    override suspend fun list(owner: AccountOwner, courseId: Int): List<DownloadedCourseFile> =
        storage {
            database.courseFileDao().list(owner.id.value, courseId).map {
                DownloadedCourseFile(it.fileId, it.name, it.mimeType)
            }
        }

    override suspend fun save(
        owner: AccountOwner,
        courseId: Int,
        file: DownloadedCourseFile,
        isCurrent: () -> Boolean,
    ) = storage {
        database.courseFileDao().save(owner, courseId, file, isCurrent)
    }

    private suspend fun <T> storage(block: suspend () -> T): T =
        try {
            block()
        } catch (error: SQLiteException) {
            throw CacheStorageException(error)
        }
}
