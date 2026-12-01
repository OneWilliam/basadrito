package org.basadrito.app.database

import androidx.room.*
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.domain.academic.*

@Entity(
    tableName = "academic_snapshots",
    foreignKeys =
        [
            ForeignKey(
                entity = LocalAccountEntity::class,
                parentColumns = ["id"],
                childColumns = ["accountKey"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class AcademicSnapshotEntity(
    @PrimaryKey val accountKey: String,
    val approvedCredits: Double?,
    val totalCredits: Double?,
    val creditsAtMillis: Long?,
    val scheduleAtMillis: Long?,
    val attendanceAtMillis: Long?,
    val teachersAtMillis: Long?,
    val tasksAtMillis: Long?,
    @ColumnInfo(defaultValue = "0") val tasksPartial: Boolean = false,
    /** Período que Intranet marca como actual; `attendance` guarda solo sus filas. */
    @ColumnInfo(defaultValue = "") val attendancePeriodId: String = "",
)

@Entity(
    tableName = "academic_classes",
    primaryKeys = ["accountKey", "position"],
    foreignKeys =
        [
            ForeignKey(
                entity = AcademicSnapshotEntity::class,
                parentColumns = ["accountKey"],
                childColumns = ["accountKey"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class AcademicClassEntity(
    val accountKey: String,
    val position: Int,
    val course: String,
    val detail: String,
    val day: String,
    val startTime: String,
    val endTime: String,
    val startIso: String,
    val endIso: String,
)

@Entity(
    tableName = "academic_attendance",
    primaryKeys = ["accountKey", "position"],
    indices = [Index(value = ["accountKey", "periodId", "course"])],
    foreignKeys =
        [
            ForeignKey(
                entity = AcademicSnapshotEntity::class,
                parentColumns = ["accountKey"],
                childColumns = ["accountKey"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class AcademicAttendanceEntity(
    val accountKey: String,
    val position: Int,
    val course: String,
    val attended: Int,
    val dictated: Int,
    @ColumnInfo(defaultValue = "") val periodId: String = "",
    @ColumnInfo(defaultValue = "") val periodLabel: String = "",
)

@Entity(
    tableName = "academic_teachers",
    primaryKeys = ["accountKey", "courseId"],
    foreignKeys =
        [
            ForeignKey(
                entity = AcademicSnapshotEntity::class,
                parentColumns = ["accountKey"],
                childColumns = ["accountKey"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class AcademicTeacherEntity(val accountKey: String, val courseId: Int, val name: String)

@Entity(
    tableName = "academic_tasks",
    primaryKeys = ["accountKey", "taskId"],
    foreignKeys =
        [
            ForeignKey(
                entity = AcademicSnapshotEntity::class,
                parentColumns = ["accountKey"],
                childColumns = ["accountKey"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class AcademicTaskEntity(
    val accountKey: String,
    val taskId: Int,
    val courseId: Int,
    val name: String,
    val dueAtEpochSeconds: Long?,
    val opensAtEpochSeconds: Long?,
    val submission: String,
    val graded: Boolean?,
    @ColumnInfo(defaultValue = "") val description: String = "",
)

/** Adjuntos del enunciado; solo metadatos, el archivo nunca se persiste. */
@Entity(
    tableName = "academic_task_attachments",
    primaryKeys = ["accountKey", "taskId", "position"],
    foreignKeys =
        [
            ForeignKey(
                entity = AcademicTaskEntity::class,
                parentColumns = ["accountKey", "taskId"],
                childColumns = ["accountKey", "taskId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class AcademicTaskAttachmentEntity(
    val accountKey: String,
    val taskId: Int,
    val position: Int,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
)

@Entity(
    tableName = "task_notification_baselines",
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
data class TaskBaselineEntity(@PrimaryKey val accountId: String)

@Entity(
    tableName = "known_academic_tasks",
    primaryKeys = ["accountId", "taskId"],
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
data class KnownTaskEntity(val accountId: String, val taskId: Int)

@Entity(
    tableName = "new_task_notices",
    primaryKeys = ["accountId", "taskId"],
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
data class NewTaskNoticeEntity(
    val accountId: String,
    val taskId: Int,
    val courseId: Int,
    val name: String,
)

data class AcademicGraph(
    @Embedded val snapshot: AcademicSnapshotEntity,
    @Relation(parentColumn = "accountKey", entityColumn = "accountKey")
    val classes: List<AcademicClassEntity>,
    @Relation(parentColumn = "accountKey", entityColumn = "accountKey")
    val attendance: List<AcademicAttendanceEntity>,
    @Relation(parentColumn = "accountKey", entityColumn = "accountKey")
    val teachers: List<AcademicTeacherEntity>,
    @Relation(parentColumn = "accountKey", entityColumn = "accountKey")
    val tasks: List<AcademicTaskEntity>,
    @Relation(parentColumn = "accountKey", entityColumn = "accountKey")
    val taskAttachments: List<AcademicTaskAttachmentEntity>,
) {
    fun toSnapshot(): AcademicSnapshot {
        val dates =
            listOf(
                    AcademicSection.CREDITS to snapshot.creditsAtMillis,
                    AcademicSection.SCHEDULE to snapshot.scheduleAtMillis,
                    AcademicSection.ATTENDANCE to snapshot.attendanceAtMillis,
                    AcademicSection.TEACHERS to snapshot.teachersAtMillis,
                    AcademicSection.TASKS to snapshot.tasksAtMillis,
                )
                .mapNotNull { (section, time) -> time?.let { section to it } }
                .toMap()
        val periods =
            attendance
                .groupBy { it.periodId to it.periodLabel }
                .map { (key, rows) ->
                    AttendancePeriod(
                        key.first,
                        key.second,
                        rows
                            .sortedBy { it.position }
                            .map {
                                CourseAttendance(
                                    it.course,
                                    it.attended,
                                    it.dictated,
                                    key.first,
                                    key.second,
                                )
                            },
                    )
                }
                .sortedByDescending { attendancePeriodRank(it.label) }
        val current =
            periods.firstOrNull {
                snapshot.attendancePeriodId.isNotBlank() && it.id == snapshot.attendancePeriodId
            } ?: periods.firstOrNull { it.id.isBlank() } ?: periods.firstOrNull()
        return AcademicSnapshot(
            credits =
                snapshot.totalCredits?.let {
                    CreditProgress(requireNotNull(snapshot.approvedCredits), it)
                },
            classes =
                if (snapshot.scheduleAtMillis == null) null
                else
                    classes
                        .sortedBy { it.position }
                        .map {
                            AcademicClass(
                                it.course,
                                it.detail,
                                it.day,
                                it.startTime,
                                it.endTime,
                                it.startIso,
                                it.endIso,
                            )
                        },
            attendance =
                if (snapshot.attendanceAtMillis == null) null else current?.entries.orEmpty(),
            teachers =
                if (snapshot.teachersAtMillis == null) null
                else teachers.associate { it.courseId to it.name },
            tasks =
                if (snapshot.tasksAtMillis == null) null
                else {
                    val attachmentsByTask = taskAttachments.groupBy { it.taskId }
                    tasks
                        .sortedWith(
                            compareBy<AcademicTaskEntity> {
                                    it.dueAtEpochSeconds ?: Long.MAX_VALUE
                                }
                                .thenBy { it.taskId }
                        )
                        .map { row ->
                            AcademicTask(
                                row.taskId,
                                row.courseId,
                                row.name,
                                row.dueAtEpochSeconds,
                                row.opensAtEpochSeconds,
                                SubmissionState.valueOf(row.submission),
                                row.graded,
                                row.description,
                                attachmentsByTask[row.taskId]
                                    .orEmpty()
                                    .sortedBy { it.position }
                                    .map { attachment ->
                                        TaskAttachment(
                                            attachment.name,
                                            attachment.mimeType,
                                            attachment.sizeBytes,
                                        )
                                    },
                            )
                        }
                },
            updatedAtMillis = dates,
            tasksPartial = snapshot.tasksPartial,
            // Los datos anteriores a la asistencia multiperíodo no tienen identificador de período.
            attendancePeriods =
                if (snapshot.attendanceAtMillis == null) null
                else periods.takeIf { list -> list.any { it.id.isNotBlank() } },
            currentAttendancePeriodId = snapshot.attendancePeriodId,
        )
    }
}

internal fun AccountOwner.academicKey() = id.value

@Dao
abstract class AcademicOverviewDao {
    @Transaction
    @Query("SELECT * FROM academic_snapshots WHERE accountKey = :accountId")
    abstract fun observe(accountId: String): Flow<AcademicGraph?>

    @Transaction
    @Query("SELECT * FROM academic_snapshots WHERE accountKey = :accountId")
    abstract suspend fun read(accountId: String): AcademicGraph?

    @Upsert abstract suspend fun put(snapshot: AcademicSnapshotEntity)

    @Insert abstract suspend fun putClasses(rows: List<AcademicClassEntity>)

    @Insert abstract suspend fun putAttendance(rows: List<AcademicAttendanceEntity>)

    @Insert abstract suspend fun putTeachers(rows: List<AcademicTeacherEntity>)

    @Insert abstract suspend fun putTasks(rows: List<AcademicTaskEntity>)

    @Insert abstract suspend fun putTaskAttachments(rows: List<AcademicTaskAttachmentEntity>)

    @Query("DELETE FROM academic_classes WHERE accountKey = :key")
    abstract suspend fun clearClasses(key: String)

    @Query("DELETE FROM academic_attendance WHERE accountKey = :key")
    abstract suspend fun clearAttendance(key: String)

    @Query("DELETE FROM academic_teachers WHERE accountKey = :key")
    abstract suspend fun clearTeachers(key: String)

    @Query("DELETE FROM academic_tasks WHERE accountKey = :key")
    abstract suspend fun clearTasks(key: String)

    @Query("DELETE FROM academic_task_attachments WHERE accountKey = :key")
    abstract suspend fun clearTaskAttachments(key: String)

    @Query("SELECT * FROM task_notification_baselines WHERE accountId = :accountId")
    abstract suspend fun taskBaseline(accountId: String): TaskBaselineEntity?

    @Query("SELECT taskId FROM known_academic_tasks WHERE accountId = :accountId")
    abstract suspend fun knownTasks(accountId: String): List<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addBaseline(row: TaskBaselineEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addKnownTasks(rows: List<KnownTaskEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addNewTaskNotices(rows: List<NewTaskNoticeEntity>)

    @Query("SELECT * FROM new_task_notices WHERE accountId = :accountId ORDER BY taskId")
    abstract fun observeNewTaskNotices(accountId: String): Flow<List<NewTaskNoticeEntity>>

    @Query("DELETE FROM new_task_notices WHERE accountId = :accountId AND taskId = :taskId")
    abstract suspend fun deleteNewTaskNotice(accountId: String, taskId: Int)

    @Query("DELETE FROM new_task_notices WHERE accountId = :accountId")
    abstract suspend fun deleteAllNewTaskNotices(accountId: String)

    @Query("DELETE FROM new_task_notices WHERE accountId = :accountId AND taskId NOT IN (:taskIds)")
    abstract suspend fun deleteMissingNewTaskNotices(accountId: String, taskIds: List<Int>)

    @Transaction
    open suspend fun acknowledgeNewTask(accountId: String, taskId: Int, isCurrent: () -> Boolean) {
        if (!isCurrent()) throw CancellationException("La cuenta cambió.")
        deleteNewTaskNotice(accountId, taskId)
        if (!isCurrent()) throw CancellationException("La cuenta cambió.")
    }

    @Transaction
    open suspend fun replace(
        owner: AccountOwner,
        data: AcademicSnapshot,
        isCurrent: () -> Boolean,
    ): Boolean {
        if (!isCurrent()) return false
        val key = owner.academicKey()
        val previous = read(key)?.toSnapshot()
        val taskTimestamp = data.updatedAtMillis[AcademicSection.TASKS]
        val incomingTasks = data.tasks
        if (
            incomingTasks != null &&
                !data.tasksPartial &&
                taskTimestamp != null &&
                taskTimestamp != previous?.updatedAtMillis?.get(AcademicSection.TASKS)
        ) {
            val existingBaseline = taskBaseline(key) != null
            val previousTasks = previous?.tasks?.takeIf { previous.tasksPartial.not() }
            if (!existingBaseline && previousTasks != null) {
                addKnownTasks(previousTasks.map { KnownTaskEntity(key, it.id) })
            }
            val known = knownTasks(key).toSet()
            if (incomingTasks.isEmpty()) deleteAllNewTaskNotices(key)
            else deleteMissingNewTaskNotices(key, incomingTasks.map { it.id })
            if (existingBaseline || previousTasks != null) {
                addNewTaskNotices(
                    incomingTasks
                        .filter { it.id !in known }
                        .map { NewTaskNoticeEntity(key, it.id, it.courseId, it.name) }
                )
            }
            addKnownTasks(incomingTasks.map { KnownTaskEntity(key, it.id) })
            addBaseline(TaskBaselineEntity(key))
        }
        put(
            AcademicSnapshotEntity(
                key,
                data.credits?.approved,
                data.credits?.total,
                data.updatedAtMillis[AcademicSection.CREDITS],
                data.updatedAtMillis[AcademicSection.SCHEDULE],
                data.updatedAtMillis[AcademicSection.ATTENDANCE],
                data.updatedAtMillis[AcademicSection.TEACHERS],
                data.updatedAtMillis[AcademicSection.TASKS],
                data.tasksPartial,
                data.currentAttendancePeriodId,
            )
        )
        clearClasses(key)
        clearAttendance(key)
        clearTeachers(key)
        clearTaskAttachments(key)
        clearTasks(key)
        putClasses(
            data.classes.orEmpty().mapIndexed { index, c ->
                AcademicClassEntity(
                    key,
                    index,
                    c.course,
                    c.detail,
                    c.day,
                    c.startTime,
                    c.endTime,
                    c.startIso,
                    c.endIso,
                )
            }
        )
        // Se reescribe la historia completa: cada período conserva sus propias filas.
        val attendanceRows =
            data.attendancePeriods?.flatMap { period -> period.entries.map { period to it } }
                ?: data.attendance.orEmpty().map { AttendancePeriod("", "") to it }
        putAttendance(
            attendanceRows.mapIndexed { index, (period, row) ->
                AcademicAttendanceEntity(
                    key,
                    index,
                    row.course,
                    row.attended,
                    row.dictated,
                    period.id,
                    period.label,
                )
            }
        )
        putTeachers(
            data.teachers.orEmpty().map { (id, name) -> AcademicTeacherEntity(key, id, name) }
        )
        putTasks(
            data.tasks.orEmpty().map {
                AcademicTaskEntity(
                    key,
                    it.id,
                    it.courseId,
                    it.name,
                    it.dueAtEpochSeconds,
                    it.opensAtEpochSeconds,
                    it.submission.name,
                    it.graded,
                    it.description,
                )
            }
        )
        putTaskAttachments(
            data.tasks.orEmpty().flatMap { task ->
                task.attachments.mapIndexed { index, attachment ->
                    AcademicTaskAttachmentEntity(
                        key,
                        task.id,
                        index,
                        attachment.name,
                        attachment.mimeType,
                        attachment.sizeBytes,
                    )
                }
            }
        )
        if (!isCurrent())
            throw CancellationException("La cuenta cambió durante la actualización académica.")
        return true
    }
}
