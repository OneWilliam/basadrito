package org.basadrito.app.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.calendar.*
import org.basadrito.app.domain.courses.CourseCacheWarning
import org.basadrito.app.domain.courses.CourseFailure
import org.basadrito.app.domain.courses.CourseSnapshot
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.domain.courses.CoursesRepository
import org.basadrito.app.domain.courses.CoursesStorageException
import org.basadrito.app.domain.diagnostics.*

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val courses: CoursesRepository,
    scope: CoroutineScope? = null,
    private val academic: AcademicRepository = NoAcademicRepository,
    private val personal: PersonalAgendaRepository = NoPersonalAgendaRepository,
    private val submissions: AssignmentSubmissionRepository = NoAssignmentSubmissionRepository,
    private val diagnostics: Diagnostics = NoDiagnostics,
) : ViewModel() {
    fun report(operation: DiagnosticOperation, error: Throwable) {
        diagnostics.report(DiagnosticEvent(operation, error::class.simpleName ?: "Exception"))
    }

    private val operationScope = scope ?: viewModelScope
    private val mutableState = MutableStateFlow(DashboardUiState())
    val state = mutableState.asStateFlow()
    private var operation: Job? = null
    private var cleared = false
    private val mutableAcademicState = MutableStateFlow(AcademicFeed())
    val academicState = mutableAcademicState.asStateFlow()
    private val mutableNewTasks = MutableStateFlow<List<NewAcademicTask>>(emptyList())
    val newTasks = mutableNewTasks.asStateFlow()
    private val newTaskObservation = operationScope.launch {
        try {
            academic.observeNewTasks().collect { if (!cleared) mutableNewTasks.value = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            report(DiagnosticOperation.ACADEMIC_OBSERVATION, error)
        }
    }

    suspend fun acknowledgeNewTask(accountId: String, taskId: Int): Result<Unit> =
        academic.acknowledgeNewTask(accountId, taskId)

    suspend fun courseGrades(period: String) = academic.courseGrades(period)

    /** Notas del período para el resumen de escritorio; `null` mientras no se consultaron. */
    private val mutableGrades = MutableStateFlow<Result<List<CourseGradeDetail>>?>(null)
    val grades = mutableGrades.asStateFlow()
    private var gradesPeriod: String? = null
    private var gradesRequest: Job? = null

    fun loadGrades(courses: List<CourseSummary>) {
        if (cleared) return
        // Varias inscripciones de períodos distintos no permiten un promedio único.
        val period =
            courses.mapNotNull(::coursePeriod).distinct().singleOrNull()
                ?: run {
                    if (gradesPeriod != null) {
                        gradesPeriod = null
                        mutableGrades.value = null
                    }
                    return
                }
        if (period == gradesPeriod && mutableGrades.value?.isSuccess == true) return
        if (period != gradesPeriod) {
            gradesPeriod = period
            mutableGrades.value = null
        }
        // Un cambio de período reemplaza la consulta anterior en lugar de ignorarla.
        gradesRequest?.cancel()
        gradesRequest = operationScope.launch {
            try {
                mutableGrades.value = courseGrades(period)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                report(DiagnosticOperation.ACADEMIC_REFRESH, error)
                mutableGrades.value = Result.failure(error)
            }
        }
    }

    suspend fun courseContents(courseId: Int) = academic.courseContents(courseId)

    suspend fun streamSyllabus(
        studentSectionId: String,
        syllabusTeacherId: String,
        write: DownloadConsumer,
    ) = academic.streamSyllabus(studentSectionId, syllabusTeacherId, write)

    suspend fun streamCourseFile(courseId: Int, file: CourseFile, write: DownloadConsumer) =
        academic.streamCourseFile(courseId, file, write)

    suspend fun downloadedFiles(courseId: Int) = academic.downloadedFiles(courseId)

    suspend fun recordDownloadedFile(
        accountId: String,
        courseId: Int,
        file: org.basadrito.app.domain.academic.DownloadedCourseFile,
    ) = academic.recordDownloadedFile(accountId, courseId, file)

    suspend fun inspectAssignment(accountId: String, courseId: Int, assignmentId: Int) =
        submissions.inspect(accountId, courseId, assignmentId)

    suspend fun saveAssignmentDraft(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ) = submissions.saveNewDraft(accountId, courseId, assignmentId, file)

    suspend fun assignmentDetail(accountId: String, courseId: Int, assignmentId: Int) =
        submissions.detail(accountId, courseId, assignmentId)

    suspend fun submitAssignment(accountId: String, courseId: Int, assignmentId: Int) =
        submissions.submit(accountId, courseId, assignmentId, acceptedStatement = true)

    suspend fun replaceAssignmentDraft(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentUploadFile,
    ) = submissions.replaceDraftFile(accountId, courseId, assignmentId, file)

    suspend fun streamTaskAttachment(
        courseId: Int,
        assignmentId: Int,
        attachment: TaskAttachment,
        write: DownloadConsumer,
    ) = academic.streamTaskAttachment(courseId, assignmentId, attachment, write)

    suspend fun streamSubmissionFile(
        accountId: String,
        courseId: Int,
        assignmentId: Int,
        file: AssignmentSubmissionFile,
        write: DownloadConsumer,
    ) = submissions.streamSubmissionFile(accountId, courseId, assignmentId, file, write)

    private val own = MutableStateFlow(emptyList<PersonalItem>())
    val personalItems = own.asStateFlow()
    private val ownError = MutableStateFlow<String?>(null)
    val personalError = ownError.asStateFlow()
    private val ownRevision = MutableStateFlow(0)
    private val ownObservation = operationScope.launch {
        ownRevision
            .flatMapLatest {
                personal.observe().catch { ownError.value = "No se pudieron abrir tus tareas." }
            }
            .collect {
                own.value = it
                ownError.value = null
            }
    }

    suspend fun savePersonal(item: PersonalItem) =
        personal.save(item).onSuccess { ownRevision.update { it + 1 } }

    suspend fun deletePersonal(id: String) =
        personal.delete(id).onSuccess { ownRevision.update { it + 1 } }

    private var academicRefresh: Job? = null
    private val academicObservation = operationScope.launch {
        try {
            academic.observe().collect { if (!cleared) mutableAcademicState.value = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            report(DiagnosticOperation.ACADEMIC_OBSERVATION, error)
            academicError()
        }
    }
    private val observation: Job = operationScope.launch {
        try {
            courses.observeCourses().collect { feed ->
                if (!cleared) {
                    val snapshot = feed.snapshot
                    mutableState.update {
                        it.copy(
                            courses = snapshot?.courses.orEmpty(),
                            source = snapshot?.source,
                            updatedAtMillis = snapshot?.updatedAtMillis,
                            refreshFailed = snapshot?.refreshFailed ?: false,
                            isLoading = feed.isRefreshing,
                            cacheWarning =
                                if (feed.storageReadFailed) CourseCacheWarning.READ_FAILED
                                else snapshot?.cacheWarning,
                            errorMessage =
                                when (feed.failure) {
                                    CourseFailure.STORAGE -> CoursesStorageException().message
                                    CourseFailure.REMOTE ->
                                        "No se pudieron cargar los cursos. Intenta nuevamente."
                                    null -> null
                                },
                        )
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            report(DiagnosticOperation.COURSE_OBSERVATION, error)
            if (!cleared) showError()
        }
    }

    init {
        loadCourses(initial = true)
    }

    fun loadCourses(initial: Boolean = false): Job? {
        if (cleared || operation?.isActive == true || state.value.isLoading) return null
        mutableState.update { it.copy(isLoading = true, errorMessage = null) }
        ownRevision.update { it + 1 }
        academicRefresh = operationScope.launch {
            try {
                academic.refresh(initial)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                report(DiagnosticOperation.ACADEMIC_REFRESH, error)
                academicError()
            }
        }
        return operationScope
            .launch {
                try {
                    courses
                        .getSnapshot(refresh = false)
                        .fold(
                            onSuccess = { it?.let(::showSnapshot) },
                            onFailure = {
                                if (!cleared)
                                    mutableState.update {
                                        it.copy(cacheWarning = CourseCacheWarning.READ_FAILED)
                                    }
                            },
                        )
                    courses
                        .refreshCourses(initial)
                        .fold(
                            onSuccess = { result -> result?.let(::showSnapshot) },
                            onFailure = { error -> if (!cleared) showError(error) },
                        )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    report(DiagnosticOperation.COURSE_REFRESH, error)
                    if (!cleared) showError()
                } finally {
                    if (!cleared) mutableState.update { it.copy(isLoading = false) }
                }
            }
            .also { operation = it }
    }

    private fun showError(error: Throwable? = null) {
        mutableState.update {
            it.copy(
                errorMessage =
                    if (error is CoursesStorageException) error.message
                    else "No se pudieron cargar los cursos. Intenta nuevamente."
            )
        }
    }

    private fun academicError() {
        if (!cleared)
            mutableAcademicState.update {
                it.copy(isRefreshing = false, failedSections = AcademicSection.entries.toSet())
            }
    }

    private fun showSnapshot(snapshot: CourseSnapshot) {
        if (!cleared)
            mutableState.update {
                it.copy(
                    courses = snapshot.courses,
                    source = snapshot.source,
                    updatedAtMillis = snapshot.updatedAtMillis,
                    refreshFailed = snapshot.refreshFailed,
                    cacheWarning = snapshot.cacheWarning,
                    errorMessage = null,
                )
            }
    }

    override fun onCleared() {
        cleared = true
        operation?.cancel()
        gradesRequest?.cancel()
        observation.cancel()
        academicObservation.cancel()
        academicRefresh?.cancel()
        ownObservation.cancel()
    }
}
