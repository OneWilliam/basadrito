package org.basadrito.app.database

import androidx.room.*
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.cancellation.CancellationException
import org.basadrito.app.data.cache.CachedCourses
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.domain.courses.CourseSummary

@Entity(tableName = "course_snapshots", primaryKeys = ["accountId"],
    foreignKeys = [ForeignKey(entity = LocalAccountEntity::class, parentColumns = ["id"],
        childColumns = ["accountId"], onDelete = ForeignKey.CASCADE)])
data class CourseSnapshotEntity(val accountId: String, val updatedAtMillis: Long)

@Entity(tableName = "courses", primaryKeys = ["accountId", "courseId"],
    foreignKeys = [ForeignKey(entity = LocalAccountEntity::class, parentColumns = ["id"],
        childColumns = ["accountId"], onDelete = ForeignKey.CASCADE)])
data class CourseEntity(val accountId: String, val courseId: Int,
    val name: String, val shortName: String, val position: Int,
    val startsAtEpochSeconds: Long? = null, val endsAtEpochSeconds: Long? = null)

/** One SQL statement keeps metadata and course rows from the same committed snapshot. */
data class ObservedCourseRow(val updatedAtMillis: Long, val courseId: Int?, val name: String?, val shortName: String?,
    val startsAtEpochSeconds: Long?, val endsAtEpochSeconds: Long?)

@Dao
abstract class CourseDao {
    @Query("""
        SELECT s.updatedAtMillis, c.courseId, c.name, c.shortName, c.startsAtEpochSeconds, c.endsAtEpochSeconds
        FROM course_snapshots AS s LEFT JOIN courses AS c
        ON s.accountId = c.accountId
        WHERE s.accountId = :accountId ORDER BY c.position
    """)
    abstract fun observe(accountId: String): Flow<List<ObservedCourseRow>>

    @Query("SELECT * FROM course_snapshots WHERE accountId = :accountId")
    abstract suspend fun snapshot(accountId: String): CourseSnapshotEntity?
    @Query("SELECT * FROM courses WHERE accountId = :accountId ORDER BY position")
    abstract suspend fun courses(accountId: String): List<CourseEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putSnapshot(snapshot: CourseSnapshotEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putCourses(courses: List<CourseEntity>)
    @Query("DELETE FROM courses WHERE accountId = :accountId")
    abstract suspend fun deleteCourses(accountId: String)
    @Query("DELETE FROM course_snapshots WHERE accountId = :accountId")
    abstract suspend fun deleteSnapshot(accountId: String)

    @Transaction
    open suspend fun read(owner: AccountOwner): CachedCourses? {
        val snapshot = snapshot(owner.id.value) ?: return null
        return CachedCourses(courses(owner.id.value).map { CourseSummary(it.courseId, it.name, it.shortName,
            it.startsAtEpochSeconds, it.endsAtEpochSeconds) }, snapshot.updatedAtMillis)
    }

    @Transaction
    open suspend fun replace(owner: AccountOwner, snapshot: CachedCourses, isCurrent: () -> Boolean): Boolean {
        if (!isCurrent()) return false
        deleteCourses(owner.id.value)
        putSnapshot(CourseSnapshotEntity(owner.id.value, snapshot.updatedAtMillis))
        putCourses(snapshot.courses.mapIndexed { index, course ->
            CourseEntity(owner.id.value, course.id, course.name, course.shortName, index,
                course.startsAtEpochSeconds, course.endsAtEpochSeconds)
        })
        // A logout/account switch during SQL execution rolls the whole replacement back.
        if (!isCurrent()) throw CancellationException("La cuenta cambió durante la actualización local.")
        return true
    }

    @Transaction
    open suspend fun delete(owner: AccountOwner) {
        deleteCourses(owner.id.value)
        deleteSnapshot(owner.id.value)
    }
}

@Database(entities = [CourseEntity::class, CourseSnapshotEntity::class, AcademicSnapshotEntity::class,
    AcademicClassEntity::class, AcademicAttendanceEntity::class, AcademicTeacherEntity::class, AcademicTaskEntity::class,
    AcademicTaskAttachmentEntity::class,
    CalendarMonthEntity::class, CalendarClassEntity::class, PersonalItemEntity::class,
    LocalAccountEntity::class, MoodleIdentityEntity::class, DownloadedCourseFileEntity::class,
    TaskBaselineEntity::class, KnownTaskEntity::class, NewTaskNoticeEntity::class],
    version = 9, autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9)], exportSchema = true)
@ConstructedBy(AcademicDatabaseConstructor::class)
abstract class AcademicDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun academicOverviewDao(): AcademicOverviewDao
    abstract fun agendaDao(): AgendaDao
    abstract fun accountIdentityDao(): AccountIdentityDao
    abstract fun courseFileDao(): CourseFileDao
}

@Suppress("KotlinNoActualForExpect")
expect object AcademicDatabaseConstructor : RoomDatabaseConstructor<AcademicDatabase> {
    override fun initialize(): AcademicDatabase
}

internal fun buildAcademicDatabase(builder: RoomDatabase.Builder<AcademicDatabase>): AcademicDatabase =
    builder.setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
