package org.basadrito.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.basadrito.app.designsystem.FeatureBackdrop
import org.basadrito.app.designsystem.FeatureScreen
import org.basadrito.app.designsystem.HomeNotice
import org.basadrito.app.designsystem.LocalNotificationCenter
import org.basadrito.app.domain.academic.AcademicSnapshot
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.academic.AssignmentSubmissionFile
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.academic.AttendancePeriod
import org.basadrito.app.domain.academic.CourseContentSection
import org.basadrito.app.domain.academic.CourseFileSaver
import org.basadrito.app.domain.academic.CourseGradeDetail
import org.basadrito.app.domain.academic.DownloadedCourseFile
import org.basadrito.app.domain.academic.latestWithData
import org.basadrito.app.domain.academic.matchingCourseClasses
import org.basadrito.app.domain.academic.uniqueCourseMatch
import org.basadrito.app.domain.courses.CourseSummary
import org.basadrito.app.domain.diagnostics.DiagnosticOperation

@Composable
fun CourseDetailRoute(
    courseId: Int,
    createViewModel: () -> DashboardViewModel,
    onBack: () -> Unit,
    accountId: String = "",
    saveCourseFile: CourseFileSaver? = null,
    openCourseFile: (suspend (String, Int, DownloadedCourseFile) -> Unit)? = null,
    discardCourseFile: (suspend (String, Int, DownloadedCourseFile) -> Unit)? = null,
    selectAssignmentFile: (suspend () -> AssignmentUploadFile?)? = null,
    onSimulate: (Int) -> Unit = {},
) {
    val model: DashboardViewModel = viewModel { createViewModel() }
    val state by model.state.collectAsStateWithLifecycle()
    val academic by model.academicState.collectAsStateWithLifecycle()
    val course = state.courses.firstOrNull { it.id == courseId }
    if (course == null) {
        FeatureScreen("Curso", onBack) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(if (state.isLoading) "Cargando curso…" else "Este curso no está disponible.")
            }
        }
    } else {
        val detail = remember(accountId, course, model) { CourseDetailData(model, course) }
        LaunchedEffect(detail) { detail.loadGrades() }
        LaunchedEffect(detail) { detail.loadContents() }
        val grades = detail.grades
        val contents = detail.contents
        val scope = rememberCoroutineScope()
        val center = LocalNotificationCenter.current
        val draft =
            remember(accountId, course.id, model, scope, center, selectAssignmentFile) {
                AssignmentDraftController(
                    accountId,
                    course.id,
                    model,
                    scope,
                    selectAssignmentFile,
                ) { task ->
                    center?.publish(
                        "assignment:${task.id}",
                        listOf(
                            HomeNotice(
                                "assignment:${task.id}",
                                "Borrador guardado",
                                task.name,
                                true,
                            )
                        ),
                    )
                }
            }
        draft.task?.let { task ->
            AssignmentDraftDialog(
                task,
                draft.policy,
                draft.file,
                draft.busy,
                draft.error,
                draft.canSelect,
                draft::select,
                draft::save,
                draft::dismiss,
            )
        }
        val files =
            remember(
                accountId,
                course.id,
                model,
                scope,
                center,
                saveCourseFile,
                openCourseFile,
                discardCourseFile,
            ) {
                CourseFilesController(
                    accountId,
                    course.id,
                    model,
                    scope,
                    saveCourseFile,
                    openCourseFile,
                    discardCourseFile,
                ) { key, notices ->
                    center?.publish(key, notices)
                }
            }
        val taskDetail =
            remember(accountId, course.id, model, scope, selectAssignmentFile) {
                TaskDetailController(accountId, course.id, model, scope, selectAssignmentFile)
            }
        LaunchedEffect(files) { if (openCourseFile != null) files.refresh() }
        val warnings = buildList {
            if (grades?.isFailure == true)
                add(
                    HomeNotice(
                        "course:${course.id}:grades",
                        "No se pudieron consultar las notas",
                        "Revisa tu conexión y vuelve a abrir el curso.",
                        false,
                    )
                )
            if (contents?.isFailure == true)
                add(
                    HomeNotice(
                        "course:${course.id}:contents",
                        "No se pudo consultar el aula virtual",
                        "Revisa tu conexión y vuelve a abrir el curso.",
                        false,
                    )
                )
        }
        LaunchedEffect(course.id, warnings, center) {
            center?.publish("course:${course.id}", warnings)
        }
        CourseDetailScreen(
            course,
            state.courses,
            academic.snapshot,
            onBack,
            academic.tasksPartial,
            grades,
            contents,
            canDownload = files.canDownload,
            downloadingFile = files.downloadingName,
            savedFiles = files.savedFiles,
            onOpenSaved = files::openFile,
            canPrepareAssignment = draft.canSelect,
            onPrepareAssignment = draft::prepare,
            taskDetail = taskDetail,
            onOpenTask = taskDetail::open,
            onDownloadTaskAttachment = { attachment ->
                taskDetail.task?.let { task ->
                    files.download(attachment.name, attachment.mimeType) { write ->
                        model.streamTaskAttachment(course.id, task.id, attachment, write)
                    }
                }
            },
            onDownloadSubmissionFile = { file ->
                taskDetail.task?.let { task ->
                    files.download(file.name, file.mimeType) { write ->
                        model.streamSubmissionFile(accountId, course.id, task.id, file, write)
                    }
                }
            },
            onContentOpenFailure = { error ->
                model.report(DiagnosticOperation.CONTENT_OPEN, error)
                center?.publish(
                    "course-link:${course.id}",
                    listOf(
                        HomeNotice(
                            "course-link:${course.id}",
                            "No se pudo abrir el contenido",
                            "Comprueba que haya una aplicación compatible e inténtalo de nuevo.",
                            false,
                        )
                    ),
                )
            },
            onSyllabus = { grade ->
                files.download("silabo.pdf", "application/pdf") { write ->
                    model.streamSyllabus(grade.studentSectionId, grade.syllabusTeacherId, write)
                }
            },
            onFile = { file ->
                files.download(file.name, file.mimeType) { write ->
                    model.streamCourseFile(course.id, file, write)
                }
            },
            onSimulate = onSimulate,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CourseDetailScreen(
    course: CourseSummary,
    courses: List<CourseSummary>,
    academic: AcademicSnapshot,
    onBack: () -> Unit,
    tasksPartial: Boolean = false,
    grades: Result<List<CourseGradeDetail>>? = null,
    contents: Result<List<CourseContentSection>>? = null,
    canDownload: Boolean = false,
    downloadingFile: String? = null,
    savedFiles: List<DownloadedCourseFile> = emptyList(),
    onOpenSaved: (DownloadedCourseFile) -> Unit = {},
    canPrepareAssignment: Boolean = false,
    onPrepareAssignment: (AcademicTask) -> Unit = {},
    taskDetail: TaskDetailController? = null,
    onOpenTask: (AcademicTask) -> Unit = {},
    onDownloadTaskAttachment: (org.basadrito.app.domain.academic.TaskAttachment) -> Unit = {},
    onDownloadSubmissionFile: (AssignmentSubmissionFile) -> Unit = {},
    onContentOpenFailure: (Throwable) -> Unit = {},
    onSyllabus: (CourseGradeDetail) -> Unit = {},
    onFile: (org.basadrito.app.domain.academic.CourseFile) -> Unit = {},
    onSimulate: (Int) -> Unit = {},
) {
    var tab by rememberSaveable(course.id) { mutableIntStateOf(0) }
    var simulateAbsence by rememberSaveable(course.id) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val desktopScroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    // Historia de asistencia: solo períodos publicados con filas; el más reciente con datos por
    // defecto.
    val attendancePeriods =
        remember(academic.attendancePeriods) {
            academic.attendancePeriods.orEmpty().filter { it.hasData }
        }
    var selectedPeriodId by rememberSaveable(course.id) { mutableStateOf("") }
    val activePeriod =
        remember(selectedPeriodId, attendancePeriods) {
            attendancePeriods.firstOrNull { it.id == selectedPeriodId }
                ?: attendancePeriods.latestWithData()
        }
    val attendance =
        remember(course, courses, activePeriod, academic.attendance) {
            uniqueCourseMatch(course, courses, activePeriod?.entries ?: academic.attendance) {
                it.course
            }
        }
    val tasks =
        remember(course.id, academic.tasks) { academic.tasks?.filter { it.courseId == course.id } }
    val pending =
        tasks
            ?.takeIf { rows -> !tasksPartial && rows.none { it.pending == null } }
            ?.count { it.pending == true }
    val grade = uniqueCourseMatch(course, courses, grades?.getOrNull()) { it.courseName }
    val classes =
        remember(course, courses, academic.classes) {
            matchingCourseClasses(course, courses, academic.classes).orEmpty()
        }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val openedTask = taskDetail?.task
        if (openedTask != null && maxWidth >= 840.dp) {
            TaskDetailDesktop(
                course,
                openedTask,
                taskDetail.state,
                taskDetail.canSelect,
                canDownload,
                downloadingFile,
                onBack = taskDetail::close,
                onRetry = taskDetail::load,
                onSelectFile = taskDetail::pick,
                onSaveDraft = taskDetail::saveDraft,
                onReplaceFile = taskDetail::replaceDraft,
                onRequestSubmit = taskDetail::requestSubmit,
                onDismissConfirm = taskDetail::dismissConfirm,
                onConfirmSubmit = taskDetail::confirmSubmit,
                onDownloadAttachment = onDownloadTaskAttachment,
                onDownloadSubmissionFile = onDownloadSubmissionFile,
            )
        } else if (maxWidth >= 840.dp) {
            CourseDetailDesktop(
                course,
                courses,
                academic,
                onBack,
                tasksPartial,
                grades,
                contents,
                canDownload,
                savedFiles,
                onOpenSaved,
                canPrepareAssignment,
                onPrepareAssignment,
                onContentOpenFailure,
                onSyllabus,
                onFile,
                onSimulate,
                onOpenTask = onOpenTask,
                tab = tab,
                onTabChange = { tab = it },
                scroll = desktopScroll,
                attendancePeriods = attendancePeriods,
                selectedPeriodId = activePeriod?.id.orEmpty(),
                onSelectPeriod = { selectedPeriodId = it },
            )
        } else {
            FeatureScreen(courseDisplayName(course.name), onBack, scrolled = scrolled) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 168.dp)) {
                        FeatureBackdrop(Modifier.matchParentSize(), home = true)
                        Column(
                            Modifier.fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 100.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                listOf(course.shortName, academic.teachers?.get(course.id))
                                    .filterNotNull()
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            classes
                                .map { it.detail }
                                .filter { it.isNotBlank() }
                                .distinct()
                                .firstOrNull()
                                ?.let {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = .7f),
                                    ) {
                                        Text(
                                            it,
                                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                        }
                    }
                    Column(
                        Modifier.widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DetailCard {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                DetailMetric(
                                    grade?.finalGrade?.takeIf { it.isNotBlank() } ?: "—",
                                    "Nota",
                                )
                                DetailMetric(
                                    attendance?.percentage?.let { "${academicNumber(it)} %" }
                                        ?: "—",
                                    "Asistencia",
                                )
                                DetailMetric(pending?.toString() ?: "—", "Pendientes")
                            }
                        }
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("Notas", "Asistencia", "Aula virtual").forEachIndexed {
                                index,
                                title ->
                                SegmentedButton(
                                    selected = tab == index,
                                    onClick = { tab = index },
                                    shape = SegmentedButtonDefaults.itemShape(index, 3),
                                    label = { Text(title, fontSize = 12.sp) },
                                )
                            }
                        }
                        when (tab) {
                            0 ->
                                DetailCard {
                                    Text(
                                        "Calificaciones",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    when {
                                        grades == null -> Text("Consultando calificaciones…")
                                        grades.isFailure -> Text("Calificaciones no disponibles.")
                                        grade == null -> Text("Calificaciones no disponibles.")
                                        else -> {
                                            if (grade.formula.isNotBlank())
                                                Text(
                                                    "Fórmula: ${grade.formula}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            if (grade.units.isEmpty())
                                                Text("No hay parciales disponibles.")
                                            grade.units.forEach { unit ->
                                                HorizontalDivider()
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement =
                                                        Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        unit.name,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                    Text(unit.total, fontWeight = FontWeight.Bold)
                                                }
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                ) {
                                                    DetailMetric(
                                                        unit.ec,
                                                        "EC · ${unit.ecPercent} %",
                                                    )
                                                    DetailMetric(
                                                        unit.ed,
                                                        "ED · ${unit.edPercent} %",
                                                    )
                                                    DetailMetric(
                                                        unit.ep,
                                                        "EP · ${unit.epPercent} %",
                                                    )
                                                }
                                            }
                                            if (
                                                grade.studentSectionId.isNotBlank() &&
                                                    grade.syllabusTeacherId.isNotBlank()
                                            )
                                                Button(
                                                    onClick = { onSyllabus(grade) },
                                                    enabled = canDownload,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Text("Descargar sílabo")
                                                }
                                        }
                                    }
                                }
                            1 -> {
                                if (attendancePeriods.size > 1) {
                                    AttendancePeriodChips(
                                        attendancePeriods,
                                        activePeriod?.id.orEmpty(),
                                    ) {
                                        selectedPeriodId = it
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AttendanceKindCard("Teoría", Modifier.weight(1f))
                                    AttendanceKindCard("Laboratorio", Modifier.weight(1f))
                                }
                                DetailCard {
                                    Text(
                                        "Asistencia oficial total",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (attendance?.percentage == null)
                                        Text(
                                            "Sin datos",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    else {
                                        Text(
                                            "${academicNumber(attendance.percentage!!)} %",
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        LinearProgressIndicator(
                                            progress = {
                                                (attendance.percentage!! / 100).toFloat()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            "${attendance.attended} de ${attendance.dictated} clases registradas",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                                DetailCard {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "¿Y si falto a la próxima clase?",
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            val simulated =
                                                attendance
                                                    ?.takeIf { it.percentage != null }
                                                    ?.let {
                                                        it.attended * 100.0 / (it.dictated + 1)
                                                    }
                                            Text(
                                                if (simulateAbsence && simulated != null)
                                                    "Asistencia total: ${academicNumber(simulated)} %"
                                                else "Simula una falta en el total oficial",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = simulateAbsence,
                                            onCheckedChange = { simulateAbsence = it },
                                            enabled = attendance?.percentage != null,
                                        )
                                    }
                                }
                                DetailCard {
                                    Text("Historial por semana", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Intranet no proporciona aquí el detalle por semana.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            2 ->
                                DetailCard {
                                    val uriHandler = LocalUriHandler.current
                                    Text(
                                        "Contenido del curso",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    when {
                                        contents == null -> Text("Consultando aula virtual…")
                                        contents.isFailure -> Text("Contenido no disponible.")
                                        contents.getOrNull().isNullOrEmpty() ->
                                            Text("No hay contenido disponible.")
                                        else ->
                                            contents.getOrNull().orEmpty().forEach { section ->
                                                Text(
                                                    section.name.ifBlank { "Sección" },
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                section.modules.forEach { module ->
                                                    val url = module.url
                                                    if (url != null)
                                                        TextButton(
                                                            onClick = {
                                                                runCatching {
                                                                        uriHandler.openUri(url)
                                                                    }
                                                                    .onFailure(onContentOpenFailure)
                                                            }
                                                        ) {
                                                            Text(module.name)
                                                        }
                                                    else
                                                        Text(
                                                            module.name,
                                                            style =
                                                                MaterialTheme.typography.bodyMedium,
                                                        )
                                                    if (module.type.isNotBlank())
                                                        Text(
                                                            module.type,
                                                            style =
                                                                MaterialTheme.typography.bodySmall,
                                                            color =
                                                                MaterialTheme.colorScheme
                                                                    .onSurfaceVariant,
                                                        )
                                                    module.files.forEach { file ->
                                                        TextButton(
                                                            onClick = { onFile(file) },
                                                            enabled = canDownload,
                                                        ) {
                                                            Text("Descargar ${file.name}")
                                                        }
                                                    }
                                                }
                                            }
                                    }
                                    HorizontalDivider()
                                    Text(
                                        "Tareas del aula virtual",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    when {
                                        tasks == null -> Text("Las tareas no están disponibles.")
                                        tasks.isEmpty() ->
                                            Text(
                                                if (tasksPartial)
                                                    "No hay tareas confirmadas para este curso."
                                                else "No hay tareas disponibles para este curso."
                                            )
                                        else ->
                                            tasks.forEach { task ->
                                                HorizontalDivider()
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(task.name, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        when (task.pending) {
                                                            true -> "Pendiente"
                                                            false -> "Entregada o calificada"
                                                            null -> "Estado no disponible"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color =
                                                            MaterialTheme.colorScheme
                                                                .onSurfaceVariant,
                                                    )
                                                    if (canPrepareAssignment)
                                                        TextButton(
                                                            onClick = { onPrepareAssignment(task) }
                                                        ) {
                                                            Text("Preparar entrega")
                                                        }
                                                }
                                            }
                                    }
                                }
                        }
                        if (savedFiles.isNotEmpty())
                            DetailCard {
                                Text(
                                    "Archivos guardados",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                savedFiles.forEach { file ->
                                    TextButton(onClick = { onOpenSaved(file) }) { Text(file.name) }
                                }
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendancePeriodChips(
    periods: List<AttendancePeriod>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Período académico",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            periods.forEach { period ->
                FilterChip(
                    selected = period.id == selectedId,
                    onClick = { onSelect(period.id) },
                    label = { Text(period.label.ifBlank { "Período" }, fontSize = 12.sp) },
                    modifier =
                        Modifier.semantics { contentDescription = "Período ${period.label}" },
                )
            }
        }
    }
}

internal fun coursePeriod(course: CourseSummary): String? {
    val short = Regex("^(\\d{2})\\.([12])\\.").find(course.shortName.trim())
    if (short != null)
        return "20${short.groupValues[1]}-${if (short.groupValues[2] == "1") "I" else "II"}"
    val name = Regex("^(\\d{2})-(I{1,2})\\b").find(course.name.trim()) ?: return null
    return "20${name.groupValues[1]}-${name.groupValues[2]}"
}

@Composable
private fun DetailMetric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AttendanceKindCard(title: String, modifier: Modifier) {
    Surface(
        modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("—", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
            Text(
                "Sin desglose disponible",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
