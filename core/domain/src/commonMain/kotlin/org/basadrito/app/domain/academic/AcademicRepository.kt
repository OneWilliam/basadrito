package org.basadrito.app.domain.academic

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class CreditProgress(val approved: Double, val total: Double) {
    init {
        require(total > 0 && total.isFinite() && approved.isFinite() && approved in 0.0..total)
    }

    val fraction: Double
        get() = approved / total
}

data class AcademicClass(
    val course: String,
    val detail: String,
    val day: String,
    val startTime: String,
    val endTime: String,
    val startIso: String,
    val endIso: String,
)

data class CourseAttendance(
    val course: String,
    val attended: Int,
    val dictated: Int,
    /** Período del que proviene la fila; vacío en datos anteriores a la asistencia multiperíodo. */
    val periodId: String = "",
    val periodLabel: String = "",
) {
    val percentage: Double?
        get() = if (dictated > 0 && attended in 0..dictated) attended * 100.0 / dictated else null
}

/** Asistencia publicada para un período académico concreto. */
data class AttendancePeriod(
    val id: String,
    val label: String,
    val entries: List<CourseAttendance> = emptyList(),
) {
    val hasData: Boolean
        get() = entries.isNotEmpty()
}

/**
 * Ordena etiquetas como "2026-II" o "2025-NIVELACION" de más antigua a más reciente. Solo
 * interpreta la etiqueta publicada por Intranet; no inventa períodos.
 */
fun attendancePeriodRank(label: String): Int {
    val normalized = label.trim().uppercase()
    val year = Regex("""(\d{4})""").find(normalized)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val term =
        when (normalized.substringAfter('-', "").trim()) {
            "I" -> 1
            "II" -> 2
            "III" -> 3
            else -> 0
        }
    return year * 10 + term
}

/** El período más reciente que efectivamente trae filas; `null` si ninguno tiene datos. */
fun List<AttendancePeriod>.latestWithData(): AttendancePeriod? = filter {
    it.hasData
}
    .maxByOrNull { attendancePeriodRank(it.label) }

enum class SubmissionState {
    UNKNOWN,
    NEW,
    DRAFT,
    SUBMITTED,
    REOPENED,
}

/** Estado informado por Moodle; un valor nuevo del proveedor no se interpreta como pendiente. */
fun submissionStateOf(providerStatus: String?): SubmissionState =
    when (providerStatus) {
        "new" -> SubmissionState.NEW
        "draft" -> SubmissionState.DRAFT
        "submitted" -> SubmissionState.SUBMITTED
        "reopened" -> SubmissionState.REOPENED
        else -> SubmissionState.UNKNOWN
    }

data class AcademicTask(
    val id: Int,
    val courseId: Int,
    val name: String,
    val dueAtEpochSeconds: Long?,
    val opensAtEpochSeconds: Long?,
    val submission: SubmissionState,
    val graded: Boolean?,
    /** Enunciado publicado por el docente, ya sin etiquetas HTML. */
    val description: String = "",
    /** Adjuntos del enunciado; solo metadatos, el archivo se descarga por separado. */
    val attachments: List<TaskAttachment> = emptyList(),
) {
    val pending: Boolean?
        get() =
            when {
                submission == SubmissionState.UNKNOWN -> null
                graded == true || submission == SubmissionState.SUBMITTED -> false
                else -> true
            }
}

/** Metadatos de un adjunto del enunciado; el tamaño es 0 cuando Moodle no lo informa. */
data class TaskAttachment(val name: String, val mimeType: String, val sizeBytes: Long = 0)

enum class AcademicSection {
    CREDITS,
    SCHEDULE,
    ATTENDANCE,
    TEACHERS,
    TASKS,
}

/** Nullable sections are unavailable; an empty successful list is a different state. */
data class AcademicSnapshot(
    val credits: CreditProgress? = null,
    val classes: List<AcademicClass>? = null,
    val attendance: List<CourseAttendance>? = null,
    val teachers: Map<Int, String>? = null,
    val tasks: List<AcademicTask>? = null,
    val updatedAtMillis: Map<AcademicSection, Long> = emptyMap(),
    val tasksPartial: Boolean = false,
    /** Asistencia de todos los períodos publicados; `attendance` sigue siendo el período actual. */
    val attendancePeriods: List<AttendancePeriod>? = null,
    val currentAttendancePeriodId: String = "",
)

data class AcademicFeed(
    val snapshot: AcademicSnapshot = AcademicSnapshot(),
    val isRefreshing: Boolean = false,
    val failedSections: Set<AcademicSection> = emptySet(),
    val storageFailed: Boolean = false,
    val tasksPartial: Boolean = false,
) {
    val hasUnknownTaskStatus: Boolean
        get() = snapshot.tasks?.any { it.pending == null } == true
}

data class CourseGradeUnit(
    val name: String,
    val total: String,
    val ec: String,
    val ecPercent: Int,
    val ed: String,
    val edPercent: Int,
    val ep: String,
    val epPercent: Int,
)

/** What Intranet published, without interpreting a provisional value as final. */
data class PublishedCourseGrade(val label: String, val value: String) {
    val isFinal: Boolean
        get() = label == "Nota Oficial" || label == "Nota Final"
}

data class CourseGradeDetail(
    val courseName: String,
    val section: String,
    val credits: String,
    val formula: String,
    val units: List<CourseGradeUnit>,
    /** Present only when Intranet explicitly labels a grade official or final. */
    val finalGrade: String?,
    val studentSectionId: String = "",
    val syllabusTeacherId: String = "",
    val publishedGrades: List<PublishedCourseGrade> = emptyList(),
)

data class CourseFile(
    val name: String,
    val mimeType: String,
    val moduleId: Int,
    val sizeBytes: Long = 0,
)

data class CourseModule(
    val name: String,
    val type: String,
    val url: String?,
    val files: List<CourseFile> = emptyList(),
    /** Id de la instancia publicada por Moodle; en una tarea coincide con el de la entrega. */
    val instanceId: Int = 0,
    /** Nombre técnico del módulo (`assign`, `forum`, `resource`…); vacío si no se informa. */
    val modName: String = "",
)

data class CourseContentSection(val name: String, val modules: List<CourseModule>)

data class DownloadedCourseFile(val id: String, val name: String, val mimeType: String)

data class NewAcademicTask(val id: Int, val courseId: Int, val name: String)

class DownloadLimitExceededException :
    IllegalStateException("El archivo supera el límite de descarga de 50 MB.")

typealias DownloadConsumer = suspend (ByteArray) -> Unit

typealias DownloadSource = suspend (DownloadConsumer) -> Result<Unit>

typealias CourseFileSaver =
    suspend (String, Int, String, String, DownloadSource) -> DownloadedCourseFile

interface AcademicRepository {
    fun messages(account: String): CampusMessages? = null

    fun observe(): Flow<AcademicFeed>

    fun observeNewTasks(): Flow<List<NewAcademicTask>> = kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun acknowledgeNewTask(accountId: String, taskId: Int): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    suspend fun refresh(initial: Boolean = false)

    suspend fun courseGrades(period: String): Result<List<CourseGradeDetail>> =
        Result.failure(UnsupportedOperationException())

    suspend fun courseContents(courseId: Int): Result<List<CourseContentSection>> =
        Result.failure(UnsupportedOperationException())

    suspend fun streamSyllabus(
        studentSectionId: String,
        syllabusTeacherId: String,
        write: DownloadConsumer,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    suspend fun streamCourseFile(
        courseId: Int,
        file: CourseFile,
        write: DownloadConsumer,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Descarga un adjunto del enunciado; la ubicación real se resuelve en el origen autenticado.
     */
    suspend fun streamTaskAttachment(
        courseId: Int,
        assignmentId: Int,
        attachment: TaskAttachment,
        write: DownloadConsumer,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    suspend fun downloadedFiles(courseId: Int): Result<List<DownloadedCourseFile>> =
        Result.failure(UnsupportedOperationException())

    suspend fun recordDownloadedFile(
        accountId: String,
        courseId: Int,
        file: DownloadedCourseFile,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())
}

/** Optional for hosts that intentionally expose only the basic course integration. */
object NoAcademicRepository : AcademicRepository {
    override fun observe(): Flow<AcademicFeed> = emptyFlow()

    override suspend fun refresh(initial: Boolean) = Unit
}
