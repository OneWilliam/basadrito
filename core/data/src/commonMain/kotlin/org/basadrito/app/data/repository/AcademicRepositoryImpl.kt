package org.basadrito.app.data.repository

import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.basadrito.app.data.cache.*
import org.basadrito.app.data.diagnostics.*
import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.intranet.dto.AcademicRecord
import org.basadrito.app.data.intranet.dto.AttendanceHistory
import org.basadrito.app.data.intranet.dto.CourseGradeDetail as IntranetCourseGradeDetail
import org.basadrito.app.data.intranet.dto.MallaCourse
import org.basadrito.app.data.intranet.format.addDays
import org.basadrito.app.data.intranet.format.isoWeekRange
import org.basadrito.app.data.intranet.format.toDoubleFlexible
import org.basadrito.app.data.moodle.dto.Assignment
import org.basadrito.app.data.moodle.moodleIntroText
import org.basadrito.app.data.moodle.summarizeWarnings
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.domain.academic.*
import org.basadrito.app.domain.auth.AccessMode
import org.basadrito.app.domain.courses.CoursesRepository

internal fun IntranetCourseGradeDetail.toDomainCourseGrade(): CourseGradeDetail =
    CourseGradeDetail(
        courseName = courseName,
        section = section,
        credits = credits,
        formula = formula,
        units = units.map {
            CourseGradeUnit(
                it.unitName,
                it.unitTotal,
                it.ec,
                it.ecPercent,
                it.ed,
                it.edPercent,
                it.ep,
                it.epPercent,
            )
        },
        finalGrade = reportedFinalGrade,
        studentSectionId = studentSectionId,
        syllabusTeacherId = syllabusTeacherId,
        publishedGrades = publishedGrades.map { PublishedCourseGrade(it.label, it.value) },
    )

class AcademicRepositoryImpl(
    private val session: AcademicSession,
    private val courses: CoursesRepository,
    private val cache: AcademicCache,
    private val diagnostics: StorageDiagnostics = ConsoleStorageDiagnostics,
    private val academicDiagnostics: AcademicDiagnostics = ConsoleAcademicDiagnostics,
    private val files: CourseFileCache? = null,
) : AcademicRepository {
    override fun messages(account: String): CampusMessages = MoodleMessages(session, account)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeNewTasks(): Flow<List<NewAcademicTask>> =
        session.activeConnection.flatMapLatest { connection ->
            if (connection == null) flowOf(emptyList())
            else
                cache.observeNewTasks(AccountOwner(requireNotNull(connection.account).id)).map {
                    if (session.isCurrent(connection)) it else emptyList()
                }
        }

    override suspend fun acknowledgeNewTask(accountId: String, taskId: Int): Result<Unit> =
        apiCall {
            val connection = requireNotNull(session.authenticated())
            require(connection.account?.id?.value == accountId) { "La cuenta cambió." }
            val owner = AccountOwner(requireNotNull(connection.account).id)
            cache.acknowledgeNewTask(owner, taskId) { session.isCurrent(connection) }
            session.requireCurrent(connection)
        }

    override suspend fun downloadedFiles(courseId: Int): Result<List<DownloadedCourseFile>> =
        apiCall {
            require(courseId > 0)
            val connection = requireNotNull(session.authenticated())
            val result =
                requireNotNull(files)
                    .list(AccountOwner(requireNotNull(connection.account).id), courseId)
            session.requireCurrent(connection)
            result
        }

    override suspend fun recordDownloadedFile(
        accountId: String,
        courseId: Int,
        file: DownloadedCourseFile,
    ): Result<Unit> = apiCall {
        require(
            courseId > 0 &&
                file.id.matches(Regex("[A-Za-z0-9._-]{1,180}")) &&
                file.name.isNotBlank()
        )
        val connection = requireNotNull(session.authenticated())
        require(connection.account?.id?.value == accountId) { "La cuenta cambió." }
        requireNotNull(files).save(
            AccountOwner(requireNotNull(connection.account).id),
            courseId,
            file,
        ) {
            session.isCurrent(connection)
        }
        session.requireCurrent(connection)
    }

    override suspend fun courseGrades(period: String): Result<List<CourseGradeDetail>> = apiCall {
        val connection = requireNotNull(session.authenticated()) { "No hay una sesión activa." }
        require(connection.mode != AccessMode.LOCAL_ONLY) { "Las notas necesitan conexión." }
        val periodOption =
            connection.clients.intranet.getPeriods().getOrThrow().singleOrNull {
                it.name.trim().equals(period, ignoreCase = true)
            } ?: error("No se pudo identificar el período del curso en Intranet.")
        val grades = connection.clients.intranet.getGradeDetails(periodOption.id).getOrThrow()
        session.requireCurrent(connection)
        grades.map(IntranetCourseGradeDetail::toDomainCourseGrade)
    }
        .also { result ->
            result.exceptionOrNull()?.let {
                academicDiagnostics.report(AcademicOperation.COURSE_GRADES, it)
            }
        }

    override suspend fun courseContents(courseId: Int): Result<List<CourseContentSection>> =
        apiCall {
            val connection = requireNotNull(session.authenticated()) { "No hay una sesión activa." }
            require(connection.mode != AccessMode.LOCAL_ONLY) {
                "Los contenidos necesitan conexión."
            }
            val identity = requireNotNull(connection.moodle)
            val sections =
                connection.clients.moodle.getCourseContents(identity.token, courseId).getOrThrow()
            session.requireCurrent(connection)
            sections.map { section ->
                CourseContentSection(
                    section.name,
                    section.modules.map {
                        CourseModule(
                            it.name,
                            it.modplural.ifBlank { it.modname },
                            it.url?.takeIf { url -> url.startsWith("https://") },
                            it.contents
                                .filter { file ->
                                    it.id > 0 &&
                                        file.type == "file" &&
                                        file.fileUrl.isNotBlank() &&
                                        file.filename.isNotBlank()
                                }
                                .map { file ->
                                    CourseFile(
                                        file.filename,
                                        file.mimetype,
                                        it.id,
                                        file.fileSize.coerceAtLeast(0),
                                    )
                                },
                            instanceId = it.instance.coerceAtLeast(0),
                            modName = it.modname,
                        )
                    },
                )
            }
        }
        .also { result ->
            result.exceptionOrNull()?.let {
                academicDiagnostics.report(AcademicOperation.COURSE_CONTENTS, it)
            }
        }

    override suspend fun streamSyllabus(
        studentSectionId: String,
        syllabusTeacherId: String,
        write: DownloadConsumer,
    ): Result<Unit> = apiCall {
        val connection = requireNotNull(session.authenticated()) { "No hay una sesión activa." }
        require(
            connection.mode != AccessMode.LOCAL_ONLY &&
                studentSectionId.matches(Regex("[A-Za-z0-9_-]{1,128}")) &&
                syllabusTeacherId.matches(Regex("[A-Za-z0-9_-]{1,128}"))
        )
        var prefix = ByteArray(0)
        var valid = false
        connection.clients.intranet
            .streamSyllabus(studentSectionId, syllabusTeacherId) { chunk ->
                session.requireCurrent(connection)
                if (!valid) {
                    prefix += chunk
                    if (prefix.size >= 5) {
                        require(prefix.copyOfRange(0, 5).decodeToString() == "%PDF-") {
                            "El sílabo no es un PDF válido."
                        }
                        valid = true
                        write(prefix)
                        prefix = ByteArray(0)
                    }
                } else write(chunk)
            }
            .getOrThrow()
        session.requireCurrent(connection)
        require(valid) { "El sílabo no es un PDF válido." }
    }

    override suspend fun streamCourseFile(
        courseId: Int,
        file: CourseFile,
        write: DownloadConsumer,
    ): Result<Unit> = apiCall {
        val connection = requireNotNull(session.authenticated()) { "No hay una sesión activa." }
        require(
            connection.mode != AccessMode.LOCAL_ONLY &&
                courseId > 0 &&
                file.moduleId > 0 &&
                file.name.isNotBlank()
        )
        val token = requireNotNull(connection.moodle).token
        val modules =
            connection.clients.moodle.getCourseContents(token, courseId).getOrThrow().flatMap {
                it.modules
            }
        val module =
            modules.singleOrNull { it.id == file.moduleId }
                ?: error("No se pudo identificar el recurso.")
        val content =
            module.contents.singleOrNull { it.type == "file" && it.filename == file.name }
                ?: error("No se pudo identificar un archivo único en el recurso.")
        session.requireCurrent(connection)
        var size = 0L
        connection.clients.moodle
            .streamFile(token, content.fileUrl) { chunk ->
                session.requireCurrent(connection)
                size += chunk.size
                write(chunk)
            }
            .getOrThrow()
        session.requireCurrent(connection)
        require(size > 0) { "El archivo descargado está vacío." }
    }

    override suspend fun streamTaskAttachment(
        courseId: Int,
        assignmentId: Int,
        attachment: TaskAttachment,
        write: DownloadConsumer,
    ): Result<Unit> = apiCall {
        val connection = requireNotNull(session.authenticated()) { "No hay una sesión activa." }
        require(
            connection.mode != AccessMode.LOCAL_ONLY &&
                courseId > 0 &&
                assignmentId > 0 &&
                attachment.name.isNotBlank()
        ) {
            "No se pudo identificar el adjunto."
        }
        val token = requireNotNull(connection.moodle).token
        val assignment =
            connection.clients.moodle
                .getAssignments(token, listOf(courseId))
                .getOrThrow()
                .assignments
                .singleOrNull { it.id == assignmentId && it.course == courseId }
                ?: error("No se pudo identificar la tarea en este curso.")
        val candidates = assignment.attachmentFiles.filter { it.filename == attachment.name }
        val match =
            candidates.singleOrNull()
                ?: candidates.singleOrNull {
                    attachment.sizeBytes <= 0 || it.fileSize == attachment.sizeBytes
                }
                ?: error("No se pudo identificar un adjunto único del enunciado.")
        session.requireCurrent(connection)
        var size = 0L
        connection.clients.moodle
            .streamFile(token, match.fileUrl) { chunk ->
                session.requireCurrent(connection)
                size += chunk.size
                write(chunk)
            }
            .getOrThrow()
        session.requireCurrent(connection)
        require(size > 0) { "El archivo descargado está vacío." }
    }

    private class Account(val connection: AcademicSession.Connection) {
        val state = MutableStateFlow(AcademicFeed())
        val revision = MutableStateFlow(0)
        var request: Deferred<Unit>? = null
        var initialized = false
    }

    private data class TaskUpdate(val tasks: List<AcademicTask>, val partial: Boolean)

    private val mutex = Mutex()
    private var account: Account? = null

    private suspend fun account(connection: AcademicSession.Connection) = mutex.withLock {
        session.requireCurrent(connection)
        account?.takeIf { it.connection === connection }
            ?: Account(connection).also { account = it }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(): Flow<AcademicFeed> =
        session.activeConnection.flatMapLatest { connection ->
            if (connection == null) flowOf(AcademicFeed())
            else
                flow {
                    val state = account(connection)
                    val owner = AccountOwner(requireNotNull(connection.account).id)
                    val local =
                        state.revision.flatMapLatest {
                            cache
                                .observe(owner)
                                .map { Result.success(it) }
                                .catch { error ->
                                    if (error !is CacheStorageException) throw error
                                    diagnostics.report(
                                        StorageArea.ACADEMIC_CACHE,
                                        StorageAction.READ,
                                        error,
                                    )
                                    emit(Result.failure(error))
                                }
                        }
                    emitAll(
                        combine(local, state.state) { saved, progress ->
                            if (!session.isCurrent(connection)) AcademicFeed()
                            else {
                                val snapshot =
                                    newest(
                                        saved.getOrNull() ?: AcademicSnapshot(),
                                        progress.snapshot,
                                    )
                                progress.copy(
                                    snapshot = snapshot,
                                    tasksPartial = snapshot.tasksPartial,
                                    storageFailed = progress.storageFailed || saved.isFailure,
                                )
                            }
                        }
                    )
                }
        }

    override suspend fun refresh(initial: Boolean) {
        val connection = session.authenticated() ?: return
        val state = account(connection)
        val work = mutex.withLock {
            session.requireCurrent(connection)
            state.request?.takeIf { !it.isCompleted }
                ?: run {
                    if (initial && state.initialized) return
                    connection.workScope
                        .async(start = CoroutineStart.LAZY) {
                            state.state.update {
                                it.copy(
                                    isRefreshing = true,
                                    failedSections = emptySet(),
                                    storageFailed = false,
                                )
                            }
                            try {
                                update(state)
                            } finally {
                                state.state.update { it.copy(isRefreshing = false) }
                                state.revision.update { it + 1 }
                            }
                        }
                        .also {
                            state.request = it
                            it.start()
                        }
                }
        }
        work.await()
    }

    @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
    private suspend fun update(state: Account) = coroutineScope {
        val correlationId = kotlin.uuid.Uuid.random().toString()
        val connection = state.connection
        val identity = requireNotNull(connection.moodle)
        val owner = AccountOwner(requireNotNull(connection.account).id)
        var storageFailed = false
        val saved =
            try {
                cache.read(owner) ?: AcademicSnapshot()
            } catch (error: CacheStorageException) {
                diagnostics.report(StorageArea.ACADEMIC_CACHE, StorageAction.READ, error)
                storageFailed = true
                state.state.value.snapshot
            }
        session.requireCurrent(connection)
        if (connection.mode == AccessMode.LOCAL_ONLY) {
            state.state.update { it.copy(snapshot = saved, storageFailed = storageFailed) }
            state.initialized = true
            return@coroutineScope
        }
        val courseRequest = async { courses.refreshCourses(initial = true) }
        val creditRequest = async {
            apiCall {
                val curriculum = connection.clients.intranet.getMalla().getOrThrow()
                val cycles = curriculum.map { it.cycle }.filter { it > 0 }
                require(cycles.isNotEmpty()) { "La malla no contiene ciclos válidos." }
                calculateCredits(
                    curriculum,
                    connection.clients.intranet
                        .getAcademicProgress(cycles.min()..cycles.max())
                        .getOrThrow(),
                )
            }
        }
        // Intranet supplies local civil dates. The institution uses UTC-05, without DST.
        val today = (Clock.System.now() - 5.hours).toString().take(10)
        val (weekStart, weekEnd) = isoWeekRange(today)
        val scheduleRequest = async {
            connection.clients.intranet.getSchedule(weekStart, addDays(weekEnd, 7)).map { rows ->
                rows.map {
                    AcademicClass(
                        it.course,
                        it.detail,
                        it.day,
                        it.startTime,
                        it.endTime,
                        it.startIso,
                        it.endIso,
                    )
                }
            }
        }
        // La asistencia histórica no cambia cada pocos minutos: con la sección fresca solo
        // se pide la página de períodos y se reutiliza lo guardado para cada período.
        val attendanceFresh =
            (saved.updatedAtMillis[AcademicSection.ATTENDANCE] ?: 0L) >=
                Clock.System.now().toEpochMilliseconds() - ATTENDANCE_FRESHNESS_MILLIS
        val skipPeriods =
            if (attendanceFresh)
                saved.attendancePeriods.orEmpty().map { it.id }.filter { it.isNotBlank() }.toSet()
            else emptySet()
        val attendanceRequest = async {
            connection.clients.intranet.getAttendance(skipPeriods).map { history ->
                mergeAttendance(history, saved)
            }
        }
        val ids = courseRequest.await().map { it?.courses.orEmpty().map { course -> course.id } }
        ids.exceptionOrNull()?.let {
            academicDiagnostics.report(AcademicOperation.COURSES, it, correlationId)
        }
        val teacherRequest = async {
            ids.fold(
                onSuccess = { connection.clients.moodle.getCourseTeachers(identity.token, it) },
                onFailure = { Result.failure(it) },
            )
        }
        val taskRequest = async {
            apiCall {
                val courseIds = ids.getOrThrow()
                val batch =
                    if (courseIds.isEmpty()) null
                    else
                        connection.clients.moodle
                            .getAssignments(identity.token, courseIds)
                            .getOrThrow()
                val warnings = batch?.warnings.orEmpty()
                summarizeWarnings(warnings)?.let {
                    academicDiagnostics.report(AcademicOperation.ASSIGNMENTS, it, correlationId)
                }
                val permits = Semaphore(4)
                val results =
                    batch
                        ?.assignments
                        .orEmpty()
                        .map { assignment ->
                            async {
                                permits.withPermit {
                                    val result =
                                        connection.clients.moodle.getSubmissionStatus(
                                            identity.token,
                                            assignment.id,
                                        )
                                    result.fold(
                                        onSuccess = { response ->
                                            val attempt = response.lastAttempt
                                            assignment.toTask(
                                                submissionStateOf(attempt?.submission?.status),
                                                attempt?.graded,
                                            ) to null
                                        },
                                        onFailure = { error ->
                                            assignment.toTask(SubmissionState.UNKNOWN, null) to
                                                error
                                        },
                                    )
                                }
                            }
                        }
                        .awaitAll()
                results
                    .firstNotNullOfOrNull { it.second }
                    ?.let {
                        academicDiagnostics.report(
                            AcademicOperation.SUBMISSION_STATUS,
                            it,
                            correlationId,
                        )
                    }
                if (
                    results.any {
                        it.first.submission == SubmissionState.UNKNOWN && it.second == null
                    }
                ) {
                    academicDiagnostics.report(
                        org.basadrito.app.domain.diagnostics.DiagnosticEvent(
                            org.basadrito.app.domain.diagnostics.DiagnosticOperation.ACADEMIC,
                            "UnknownSubmissionStatus",
                            source = "ACADEMIC",
                            action = AcademicOperation.SUBMISSION_STATUS.name,
                            correlationId = correlationId,
                        )
                    )
                }
                TaskUpdate(results.map { it.first }, warnings.isNotEmpty())
            }
        }
        val credits = creditRequest.await()
        val schedule = scheduleRequest.await()
        val attendance = attendanceRequest.await()
        val teachers = teacherRequest.await()
        val tasks = taskRequest.await()
        session.requireCurrent(connection)
        credits.exceptionOrNull()?.let {
            academicDiagnostics.report(AcademicOperation.CREDITS, it, correlationId)
        }
        schedule.exceptionOrNull()?.let {
            academicDiagnostics.report(AcademicOperation.WEEK_SCHEDULE, it, correlationId)
        }
        attendance.exceptionOrNull()?.let {
            academicDiagnostics.report(AcademicOperation.ATTENDANCE, it, correlationId)
        }
        teachers.exceptionOrNull()?.let {
            academicDiagnostics.report(AcademicOperation.TEACHERS, it, correlationId)
        }
        tasks.exceptionOrNull()?.let {
            academicDiagnostics.report(AcademicOperation.ASSIGNMENTS, it, correlationId)
        }
        val taskUpdate = tasks.getOrNull()
        val partial = taskUpdate?.partial == true
        val mergedTasks = taskUpdate?.let { update ->
            if (partial)
                (saved.tasks.orEmpty().associateBy { it.id } + update.tasks.associateBy { it.id })
                    .values
                    .toList()
            else update.tasks
        }
        val results =
            mapOf(
                AcademicSection.CREDITS to credits.isSuccess,
                AcademicSection.SCHEDULE to schedule.isSuccess,
                AcademicSection.ATTENDANCE to attendance.isSuccess,
                AcademicSection.TEACHERS to teachers.isSuccess,
                AcademicSection.TASKS to tasks.isSuccess,
            )
        val now = Clock.System.now().toEpochMilliseconds()
        val attendanceUpdate = attendance.getOrNull()
        // Sin descargas nuevas (todo caché) o con algún período fallido, la sección no se
        // marca como fresca: así el próximo refresco reintenta y no se congela el historial.
        val timestamped =
            if (attendanceUpdate != null && attendanceUpdate.refreshed && !attendanceUpdate.partial)
                results
            else results + mapOf(AcademicSection.ATTENDANCE to false)
        val updated =
            saved.copy(
                credits = credits.getOrNull() ?: saved.credits,
                classes = schedule.getOrNull() ?: saved.classes,
                attendance = attendanceUpdate?.entries ?: saved.attendance,
                attendancePeriods = attendanceUpdate?.periods ?: saved.attendancePeriods,
                currentAttendancePeriodId =
                    attendanceUpdate?.currentPeriodId?.takeIf { it.isNotBlank() }
                        ?: saved.currentAttendancePeriodId,
                teachers = teachers.getOrNull() ?: saved.teachers,
                tasks = mergedTasks ?: saved.tasks,
                tasksPartial = taskUpdate?.partial ?: saved.tasksPartial,
                updatedAtMillis =
                    saved.updatedAtMillis + timestamped.filterValues { it }.mapValues { now },
            )
        val failed =
            results.filterValues { !it }.keys +
                if (
                    partial ||
                        taskUpdate?.tasks?.any { it.submission == SubmissionState.UNKNOWN } == true
                )
                    setOf(AcademicSection.TASKS)
                else emptySet()
        if (results.any { it.value }) {
            val persisted =
                try {
                    cache.replace(owner, updated) { session.isCurrent(connection) }
                } catch (error: CacheStorageException) {
                    diagnostics.report(StorageArea.ACADEMIC_CACHE, StorageAction.WRITE, error)
                    false
                }
            storageFailed = storageFailed || !persisted
        }
        session.requireCurrent(connection)
        state.state.update {
            it.copy(
                snapshot = updated,
                failedSections = failed,
                storageFailed = storageFailed,
                tasksPartial = updated.tasksPartial,
            )
        }
        state.initialized = results.any { it.value }
    }
}

/**
 * Tarea del resumen académico: el enunciado y sus adjuntos viajan con ella para la pantalla de
 * tarea.
 */
private fun Assignment.toTask(submission: SubmissionState, graded: Boolean?) =
    AcademicTask(
        id = id,
        courseId = course,
        name = name,
        dueAtEpochSeconds = dueDate.takeIf { it > 0 },
        opensAtEpochSeconds = allowSubmissionsFromDate.takeIf { it > 0 },
        submission = submission,
        graded = graded,
        description = moodleIntroText(intro),
        attachments =
            attachmentFiles.map {
                TaskAttachment(it.filename, it.mimeType, it.fileSize.coerceAtLeast(0))
            },
    )

/** Only explicit approval counts. Repeated attempts never add the same curriculum credits twice. */
internal fun calculateCredits(
    curriculum: List<MallaCourse>,
    records: List<AcademicRecord>,
): CreditProgress {
    require(curriculum.isNotEmpty()) { "La malla no está disponible." }
    val plan =
        curriculum
            .groupBy { it.code.trim() }
            .mapValues { (_, rows) ->
                val values = rows.map { it.credits.toDoubleFlexible() }.distinct()
                require(values.size == 1 && values.single() != null && values.single()!! > 0) {
                    "Créditos de malla no válidos."
                }
                values.single()!!
            }
    require(plan.keys.none { it.isBlank() }) { "La malla no identifica los cursos." }
    fun code(row: AcademicRecord) =
        row.courseCode.trim().ifBlank {
            Regex("\\b\\d{2}\\.[0-9A-Z]{5,9}\\b").find(row.course)?.value.orEmpty()
        }
    // A plan row with no attempt/grade is not an unknown completed attempt.
    require(
        records.none { row ->
            code(row) in plan &&
                row.approved == null &&
                (row.grade.trim() !in setOf("", "-", "—") ||
                    row.attempt.trim() !in setOf("", "0", "-"))
        }
    ) {
        "El estado de un intento académico no está disponible."
    }
    val approved = records.filter { it.approved == true }.map(::code).toSet()
    val slotPattern = Regex("\\d{2}\\.\\d{2}ELC\\d+")
    val alternativePattern = Regex("\\d{2}\\.\\d{3}E\\d+")
    val cycles = curriculum.groupBy { it.cycle }
    val replaced = mutableSetOf<String>()
    var electiveTotal = 0.0
    var electiveApproved = 0.0
    for ((cycle, rows) in cycles) {
        val slots = rows.map { it.code.trim() }.distinct().filter { slotPattern.matches(it) }
        val alternatives =
            rows.map { it.code.trim() }.distinct().filter { alternativePattern.matches(it) }
        if (slots.isEmpty() || alternatives.isEmpty()) continue
        require(cycle > 0) { "No se pudo identificar el ciclo del electivo." }
        val values = (slots + alternatives).map { plan.getValue(it) }.distinct()
        require(values.size == 1) {
            "Las alternativas electivas requieren una equivalencia explícita de créditos."
        }
        val credit = values.single()
        electiveTotal += slots.size * credit
        // A generic slot and the chosen subject can describe the same approval.
        electiveApproved +=
            maxOf(slots.count { it in approved }, alternatives.count { it in approved })
                .coerceAtMost(slots.size) * credit
        replaced += slots + alternatives
    }
    val mandatory = plan.filterKeys { it !in replaced }
    return CreditProgress(
        mandatory.filterKeys { it in approved }.values.sum() + electiveApproved,
        mandatory.values.sum() + electiveTotal,
    )
}

/**
 * Merge each independently refreshed section; unavailable sources never erase older successful
 * data.
 */
private fun newest(local: AcademicSnapshot, remote: AcademicSnapshot): AcademicSnapshot {
    fun use(section: AcademicSection) =
        (remote.updatedAtMillis[section] ?: -1) >= (local.updatedAtMillis[section] ?: 0)
    val attendance = use(AcademicSection.ATTENDANCE)
    return AcademicSnapshot(
        credits = if (use(AcademicSection.CREDITS)) remote.credits else local.credits,
        classes = if (use(AcademicSection.SCHEDULE)) remote.classes else local.classes,
        attendance = if (attendance) remote.attendance else local.attendance,
        teachers = if (use(AcademicSection.TEACHERS)) remote.teachers else local.teachers,
        tasks = if (use(AcademicSection.TASKS)) remote.tasks else local.tasks,
        updatedAtMillis =
            (local.updatedAtMillis.keys + remote.updatedAtMillis.keys).associateWith { section ->
                maxOf(local.updatedAtMillis[section] ?: 0, remote.updatedAtMillis[section] ?: 0)
            },
        tasksPartial = if (use(AcademicSection.TASKS)) remote.tasksPartial else local.tasksPartial,
        attendancePeriods = if (attendance) remote.attendancePeriods else local.attendancePeriods,
        currentAttendancePeriodId =
            if (attendance) remote.currentAttendancePeriodId else local.currentAttendancePeriodId,
    )
}

/** Cada período reemplaza solo sus propias filas; los períodos ausentes conservan lo guardado. */
private fun mergeAttendance(history: AttendanceHistory, saved: AcademicSnapshot): AttendanceUpdate {
    val fetched =
        history.entries
            .groupBy { it.periodId }
            .map { (id, rows) ->
                val label = rows.first().periodLabel
                AttendancePeriod(
                    id,
                    label,
                    rows.map {
                        CourseAttendance(
                            it.course,
                            it.attended,
                            it.dictated,
                            periodId = id,
                            periodLabel = label,
                        )
                    },
                )
            }
    // El período recién descargado sustituye a su versión guardada; el resto se conserva.
    val merged =
        (saved.attendancePeriods.orEmpty().associateBy { it.id } + fetched.associateBy { it.id })
            .values
            .sortedByDescending { attendancePeriodRank(it.label) }
    val currentId = history.currentPeriodId.ifBlank { saved.currentAttendancePeriodId }
    val current =
        merged.firstOrNull { currentId.isNotBlank() && it.id == currentId }
            ?: merged.firstOrNull { it.id.isBlank() }
            ?: merged.firstOrNull()
    return AttendanceUpdate(
        current?.entries.orEmpty(),
        merged,
        current?.id.orEmpty(),
        history.partial,
        history.refreshed,
    )
}

private data class AttendanceUpdate(
    val entries: List<CourseAttendance>,
    val periods: List<AttendancePeriod>,
    val currentPeriodId: String,
    val partial: Boolean = false,
    val refreshed: Boolean = false,
)

private const val ATTENDANCE_FRESHNESS_MILLIS = 6L * 60 * 60 * 1000
